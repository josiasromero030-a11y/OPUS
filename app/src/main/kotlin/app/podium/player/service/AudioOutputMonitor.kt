package app.podium.player.service

import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.mochyy.mochymusic.playback.MusicService
import com.mochyy.mochymusic.playback.audio.AudioOutputs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

enum class AudioRoute { SPEAKER, WIRED, BLUETOOTH, OTHER }

data class AudioOutputDevice(
    val id: String,
    val name: String,
    val route: AudioRoute,
    val selected: Boolean,
    val transferable: Boolean,
    val active: Boolean = selected,
    val detail: String? = null,
    val actionWhenSelected: Boolean = false,
)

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

/** Vintage is a presentation of OPUS's actual AudioOutputs and Cast service, never a second router.
 * The app service owns the Android callbacks and the preferred output. This adapter owns only
 * screen-scoped flows, disposed with the Vintage graph.
 */
class AudioOutputMonitor(
    private val context: Context,
    private val service: MusicService,
    private val volume: SystemVolumeController,
    scope: CoroutineScope,
) {
    private val outputs = service.audioOutputs
    private val cast = service.castConnectionHandler
    private val casting = cast?.isCasting ?: MutableStateFlow(false)
    private val castingTo = cast?.castDeviceName ?: MutableStateFlow<String?>(null)
    private val connecting = cast?.isConnecting ?: MutableStateFlow(false)
    private val tapped = MutableStateFlow<String?>(null)
    private val _error = MutableStateFlow<String?>(null)
    val error = _error
    val pending = combine(connecting, tapped) { busy, target -> target?.takeIf { busy } }
        .stateIn(scope, SharingStarted.WhileSubscribed(0), null)
    val state = combine(outputs.devices, casting, castingTo, volume.state) { local, remote, receiver, level ->
        val active = local.firstOrNull { it.isActive }
        if (remote) AudioOutputState(AudioRoute.OTHER, level.level == 0, receiver ?: "Cast")
        else AudioOutputState(active?.kind?.route() ?: AudioRoute.SPEAKER, level.level == 0,
            active?.let(::label), confirmed = active != null)
    }.stateIn(scope, SharingStarted.WhileSubscribed(0), AudioOutputState(AudioRoute.SPEAKER, volume.state.value.level == 0, confirmed = false))

    val devices = combine(outputs.devices, casting, castingTo, cast?.targets ?: MutableStateFlow(emptyList()), pending) { local, remote, receiver, targets, inFlight ->
        buildList {
            add(AudioOutputDevice("auto", "Automatic", AudioRoute.OTHER, !remote && local.none { it.isChosen }, true,
                active = false, detail = "Let Android choose the output"))
            for (device in local) {
                val detail = buildList {
                    if (device.kind == AudioOutputs.Kind.USB) {
                        device.maxSampleRate?.let { add("${it / 1000} kHz") }
                        device.bitDepths.maxOrNull()?.let { add("$it-bit") }
                    }
                    if (device.isActive && !remote) add("En uso")
                }.joinToString(" · ").ifBlank { null }
                add(AudioOutputDevice("local:${device.id}", label(device), device.kind.route(), device.isChosen && !remote,
                    true, active = device.isActive && !remote, detail = detail))
            }
            if (remote) add(AudioOutputDevice("cast-active", receiver ?: "Cast", AudioRoute.OTHER, true, true,
                detail = "Disconnect", actionWhenSelected = true))
            targets.filter { it.name != receiver || !remote }.forEach { target ->
                val id = "cast:${target.id}"
                add(AudioOutputDevice(id, target.name, AudioRoute.OTHER, false, true,
                    detail = if (id == inFlight) "Conectando…" else target.detail ?: "Cast"))
            }
        }
    }.stateIn(scope, SharingStarted.WhileSubscribed(0), emptyList())

    val musicVolume = service.playerVolume
    val castVolume = cast?.castVolume ?: MutableStateFlow(1f)
    val isCasting = casting
    val deviceVolume = volume.state

    fun stepMusic(delta: Int) {
        if (casting.value) cast?.setVolume((castVolume.value + delta * .05f).coerceIn(0f, 1f))
        else musicVolume.value = (musicVolume.value + delta * .05f).coerceIn(0f, 1f)
    }
    fun stepDevice(delta: Int) = volume.step(delta)
    fun startDiscovery() { cast?.startDiscovery() }
    fun stopDiscovery() { cast?.stopDiscovery() }
    fun refresh() = volume.refresh()

    fun selectDevice(id: String): Boolean = runCatching {
        _error.value = null
        when {
            id == "auto" -> {
                if (casting.value) cast?.disconnect()
                service.setPreferredAudioDevice(null)
            }
            id == "cast-active" -> cast?.disconnect()
            id.startsWith("local:") -> {
                val deviceId = id.substringAfter(':').toInt()
                if (outputs.devices.value.none { it.id == deviceId }) return false
                if (casting.value) cast?.disconnect()
                service.setPreferredAudioDevice(deviceId)
            }
            id.startsWith("cast:") -> {
                val handler = cast ?: return false
                tapped.value = id
                handler.connectTo(id.substringAfter(':'))
            }
            else -> return false
        }
        true
    }.getOrElse {
        _error.value = "No se pudo cambiar la salida de audio."
        false
    }

    /** Same pairing destination as OPUS's modern DeviceOutputSheet. */
    fun openSystemSelector(): Boolean = runCatching {
        context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    }.getOrElse { false }

    private fun label(device: AudioOutputs.Device): String = device.name.ifBlank {
        when (device.kind) {
            AudioOutputs.Kind.PHONE -> "Altavoz del teléfono"
            AudioOutputs.Kind.WIRED -> "Auriculares"
            AudioOutputs.Kind.USB -> "USB DAC"
            AudioOutputs.Kind.BLUETOOTH -> "Bluetooth"
            AudioOutputs.Kind.HDMI -> "HDMI"
        }
    }
    private fun AudioOutputs.Kind.route(): AudioRoute = when (this) {
        AudioOutputs.Kind.PHONE -> AudioRoute.SPEAKER
        AudioOutputs.Kind.WIRED, AudioOutputs.Kind.USB -> AudioRoute.WIRED
        AudioOutputs.Kind.BLUETOOTH -> AudioRoute.BLUETOOTH
        AudioOutputs.Kind.HDMI -> AudioRoute.OTHER
    }
}
