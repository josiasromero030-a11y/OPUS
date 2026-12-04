package app.podium.player.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaRouter2
import android.media.MediaRoute2Info
import android.provider.Settings
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Where the phone's music is heard (D-52). */
enum class AudioRoute { SPEAKER, WIRED, BLUETOOTH, OTHER }

/** A real route exposed to this app; only transferable routes offer an in-app selection. */
data class AudioOutputDevice(val id: String, val name: String, val route: AudioRoute, val selected: Boolean, val transferable: Boolean)

/** The music output as the status bar shows it: where it goes, and whether it's silenced. */
data class AudioOutputState(
    val route: AudioRoute,
    val muted: Boolean,
    val deviceName: String? = null,
    val confirmed: Boolean = true,
) {
    val displayName: String get() = deviceName?.takeIf { it.isNotBlank() } ?: when (route) {
        AudioRoute.SPEAKER -> "Altavoz del teléfono"
        AudioRoute.WIRED -> "Auriculares"
        AudioRoute.BLUETOOTH -> "Bluetooth"
        AudioRoute.OTHER -> "Salida de audio"
    }
}

/**
 * The media output, kept current (D-52): the route media plays to — asked of the system on
 * Android 13+, otherwise inferred from what's connected (Bluetooth before wired before the
 * speaker) — and whether media volume is muted or at zero. Updated when outputs come and go and
 * when volume changes; [refresh] covers a route switched in the system's output picker.
 */
class AudioOutputMonitor(context: Context) {
    private val appContext = context.applicationContext
    private val router = if (Build.VERSION.SDK_INT >= 30) runCatching { MediaRouter2.getInstance(appContext) }.getOrNull() else null
    private val audio = context.getSystemService(AudioManager::class.java)
    private val _state = MutableStateFlow(read())
    val state: StateFlow<AudioOutputState> = _state.asStateFlow()
    private val _devices = MutableStateFlow<List<AudioOutputDevice>>(emptyList())
    val devices: StateFlow<List<AudioOutputDevice>> = _devices.asStateFlow()
    private val _pending = MutableStateFlow<String?>(null)
    val pending: StateFlow<String?> = _pending.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()
    private val handler = Handler(Looper.getMainLooper())
    private val transferTimeout = Runnable {
        if (_pending.value != null) {
            refresh()
            if (_pending.value != null) {
                _pending.value = null
                _error.value = "No se pudo cambiar la salida. Puedes usar Más dispositivos."
            }
        }
    }

    init {
        if (Build.VERSION.SDK_INT >= 30) runCatching {
            router?.registerControllerCallback(ContextCompat.getMainExecutor(appContext), object : MediaRouter2.ControllerCallback() {
                override fun onControllerUpdated(controller: MediaRouter2.RoutingController) = refresh()
            })
            router?.registerTransferCallback(ContextCompat.getMainExecutor(appContext), object : MediaRouter2.TransferCallback() {
                override fun onTransfer(oldController: MediaRouter2.RoutingController, newController: MediaRouter2.RoutingController) = refresh()
                override fun onTransferFailure(route: MediaRoute2Info) {
                    if (_pending.value == route.id) {
                        handler.removeCallbacks(transferTimeout)
                        _pending.value = null
                        _error.value = "No se pudo conectar con ${route.name}."
                        refresh()
                    }
                }
            })
            router?.registerRouteCallback(ContextCompat.getMainExecutor(appContext), object : MediaRouter2.RouteCallback() {
                override fun onRoutesAdded(routes: List<MediaRoute2Info>) = refresh()
                override fun onRoutesRemoved(routes: List<MediaRoute2Info>) = refresh()
                override fun onRoutesChanged(routes: List<MediaRoute2Info>) = refresh()
                override fun onRoutesUpdated(routes: List<MediaRoute2Info>) = refresh()
            }, android.media.RouteDiscoveryPreference.Builder(listOf(MediaRoute2Info.FEATURE_LIVE_AUDIO), false).build())
        }
        audio.registerAudioDeviceCallback(
            object : AudioDeviceCallback() {
                override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) = refresh()
                override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) = refresh()
            },
            Handler(Looper.getMainLooper()),
        )
        ContextCompat.registerReceiver(
            context.applicationContext,
            object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) = refresh()
            },
            IntentFilter().apply {
                addAction(VOLUME_CHANGED_ACTION)
                addAction(STREAM_MUTE_CHANGED_ACTION)
                addAction(AudioManager.ACTION_HEADSET_PLUG)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        refresh()
    }

    fun refresh() {
        _state.value = read()
        _devices.value = if (Build.VERSION.SDK_INT >= 30) runCatching {
            val current = controller()
            outputChoices(current?.selectedRoutes.orEmpty(), router?.routes.orEmpty(), current?.transferableRoutes.orEmpty())
        }.getOrDefault(emptyList()) else emptyList()
        if (_devices.value.isEmpty()) {
            val current = _state.value
            _devices.value = listOf(AudioOutputDevice("active", current.displayName, current.route, selected = current.confirmed, transferable = false))
        }
        if (_pending.value != null && _devices.value.any { it.id == _pending.value && it.selected }) {
            handler.removeCallbacks(transferTimeout)
            _pending.value = null
            _error.value = null
        }
    }

    /** Request a transfer, but keep the old output selected until Android confirms it. */
    fun selectDevice(id: String): Boolean {
        refresh()
        if (_devices.value.any { it.id == id && it.selected }) return true
        if (Build.VERSION.SDK_INT < 30) return false
        val route = runCatching { controller()?.transferableRoutes?.firstOrNull { it.id == id } }.getOrNull() ?: return false
        return runCatching {
            _error.value = null
            _pending.value = id
            handler.removeCallbacks(transferTimeout)
            handler.postDelayed(transferTimeout, 10_000)
            requireNotNull(router).transferTo(route)
            true
        }.getOrElse {
            handler.removeCallbacks(transferTimeout)
            _pending.value = null
            _error.value = "Android no permite cambiar esta salida desde Podium. Usa Más dispositivos."
            false
        }
    }

    @androidx.annotation.RequiresApi(30)
    private fun controller() = router?.controllers?.lastOrNull { !it.isReleased && it.selectedRoutes.isNotEmpty() }
        ?: router?.systemController

    private fun read(): AudioOutputState {
        val muted = audio.isStreamMute(AudioManager.STREAM_MUSIC) || audio.getStreamVolume(AudioManager.STREAM_MUSIC) == 0
        val selected = if (Build.VERSION.SDK_INT >= 30) runCatching {
            controller()?.selectedRoutes?.firstOrNull()
        }.getOrNull() else null
        val usageDevice = if (Build.VERSION.SDK_INT >= 33) {
            val media = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
            runCatching { audio.getAudioDevicesForAttributes(media).firstOrNull() }.getOrNull()
        } else null
        val connected = runCatching { audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).asList() }.getOrDefault(emptyList())
        val observed = if (Build.VERSION.SDK_INT >= 34 && selected != null) mediaRouteOf(selected.type) else null
        val selectedName = selected?.name?.toString()
        val namedDevice = selectedName?.let { name -> connected.firstOrNull { it.productLabel() == name } }
        val kind = observed ?: namedDevice?.let { routeOf(it.type) }
            ?: usageDevice?.let { routeOf(it.type) } ?: if (selected != null) AudioRoute.OTHER else connectedRoute(connected)
        val name = selectedName ?: usageDevice?.productLabel()
            ?: connected.firstOrNull { kind != AudioRoute.SPEAKER && routeOf(it.type) == kind }?.productLabel()
        return AudioOutputState(kind, muted, name, confirmed = selected != null || usageDevice != null)
    }

    private fun AudioDeviceInfo.productLabel(): String? = runCatching { productName.toString() }
        .getOrNull()?.takeIf { it.isNotBlank() }

    /** Android 14+ exposes the real system output picker; older phones use the media-volume panel. */
    fun openSystemSelector(): Boolean {
        if (Build.VERSION.SDK_INT >= 34 && runCatching { router?.showSystemOutputSwitcher() == true }.getOrDefault(false)) return true
        return runCatching {
            appContext.startActivity(Intent(Settings.Panel.ACTION_VOLUME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        }.getOrElse {
            runCatching { appContext.startActivity(Intent(Settings.ACTION_SOUND_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true }.getOrDefault(false)
        }
    }

    private fun connectedRoute(devices: List<AudioDeviceInfo>): AudioRoute {
        val connected = devices.map { routeOf(it.type) }.toSet()
        return when {
            AudioRoute.BLUETOOTH in connected -> AudioRoute.BLUETOOTH
            AudioRoute.WIRED in connected -> AudioRoute.WIRED
            else -> AudioRoute.SPEAKER
        }
    }

    companion object {
        @androidx.annotation.RequiresApi(30)
        internal fun outputChoices(selected: List<MediaRoute2Info>, available: List<MediaRoute2Info>, transferable: List<MediaRoute2Info>): List<AudioOutputDevice> {
            val selectedIds = selected.map { it.id }.toSet()
            val transferableIds = transferable.map { it.id }.toSet()
            return (selected + transferable + available).distinctBy { it.id }.map { route ->
                val kind = if (Build.VERSION.SDK_INT >= 34) mediaRouteOf(route.type) else AudioRoute.OTHER
                AudioOutputDevice(route.id, route.name.toString(), kind, route.id in selectedIds, route.id in transferableIds)
            }
        }

        private fun mediaRouteOf(type: Int): AudioRoute = when (type) {
            MediaRoute2Info.TYPE_BUILTIN_SPEAKER -> AudioRoute.SPEAKER
            MediaRoute2Info.TYPE_BLUETOOTH_A2DP, MediaRoute2Info.TYPE_BLE_HEADSET, MediaRoute2Info.TYPE_HEARING_AID -> AudioRoute.BLUETOOTH
            MediaRoute2Info.TYPE_WIRED_HEADPHONES, MediaRoute2Info.TYPE_WIRED_HEADSET, MediaRoute2Info.TYPE_USB_HEADSET, MediaRoute2Info.TYPE_USB_DEVICE -> AudioRoute.WIRED
            else -> AudioRoute.OTHER
        }
        /** System broadcasts sent on any stream volume or mute change. */
        private const val VOLUME_CHANGED_ACTION = "android.media.VOLUME_CHANGED_ACTION"
        private const val STREAM_MUTE_CHANGED_ACTION = "android.media.STREAM_MUTE_CHANGED_ACTION"

        fun routeOf(type: Int): AudioRoute = when (type) {
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE, AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> AudioRoute.SPEAKER
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLUETOOTH_SCO, AudioDeviceInfo.TYPE_HEARING_AID,
            AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_SPEAKER, AudioDeviceInfo.TYPE_BLE_BROADCAST -> AudioRoute.BLUETOOTH
            AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_LINE_ANALOG, AudioDeviceInfo.TYPE_LINE_DIGITAL, AudioDeviceInfo.TYPE_AUX_LINE -> AudioRoute.WIRED
            else -> AudioRoute.OTHER
        }
    }
}
