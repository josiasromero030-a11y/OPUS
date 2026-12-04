package app.podium.player.service

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class BluetoothAccess { UNSUPPORTED, PERMISSION_REQUIRED, OFF, TURNING_ON, ON }
enum class BluetoothDiscovery { IDLE, SEARCHING, COMPLETE, FAILED }
enum class BluetoothProblem { DISCOVERY_PERMISSION, DISCOVERY_FAILED, PAIRING_FAILED }

data class BluetoothAudioDevice(val id: String, val name: String?, val connected: Boolean = false)
data class BluetoothAudioState(
    val access: BluetoothAccess = BluetoothAccess.UNSUPPORTED,
    val discovery: BluetoothDiscovery = BluetoothDiscovery.IDLE,
    val bonded: List<BluetoothAudioDevice> = emptyList(),
    val nearby: List<BluetoothAudioDevice> = emptyList(),
    val pairing: String? = null,
    val problem: BluetoothProblem? = null,
)

/** Bluetooth APIs here observe audio profiles. Android owns the actual connection and media routing. */
@SuppressLint("MissingPermission") // Every adapter operation checks the runtime permission first.
class BluetoothAudioManager(context: Context) {
    private val app = context.applicationContext
    private val adapter get() = app.getSystemService(BluetoothManager::class.java)?.adapter
    private val seen = linkedMapOf<String, BluetoothDevice>()
    private val profiles = mutableMapOf<Int, BluetoothProfile>()
    private val requestedProfiles = mutableSetOf<Int>()
    private var observing = false
    private var discovering = false
    private val _state = MutableStateFlow(BluetoothAudioState())
    val state = _state.asStateFlow()

    val connectionPermissions: Array<String> get() = if (Build.VERSION.SDK_INT >= 31)
        arrayOf(Manifest.permission.BLUETOOTH_CONNECT) else emptyArray()

    val discoveryPermissions: Array<String> get() = if (Build.VERSION.SDK_INT >= 31)
        arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
    else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)

    private val connectionAllowed get() = connectionPermissions.all(::granted)
    fun discoveryAllowed() = discoveryPermissions.all(::granted)

    private fun granted(permission: String) =
        ContextCompat.checkSelfPermission(app, permission) == PackageManager.PERMISSION_GRANTED

    private val listener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
            if (observing && connectionAllowed) {
                profiles[profile] = proxy
                refresh()
            } else runCatching { adapter?.closeProfileProxy(profile, proxy) }
        }

        override fun onServiceDisconnected(profile: Int) {
            profiles.remove(profile)
            requestedProfiles.remove(profile)
            refresh()
        }
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val device = intent.device()
            when (intent.action) {
                BluetoothDevice.ACTION_FOUND -> if (discovering && device != null && connectionAllowed) {
                    seen[device.address] = device
                }
                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> if (discovering) {
                    discovering = false
                    _state.value = _state.value.copy(discovery = BluetoothDiscovery.COMPLETE)
                }
                BluetoothDevice.ACTION_BOND_STATE_CHANGED -> if (device != null && device.address == _state.value.pairing) {
                    val bond = runCatching { device.bondState }.getOrDefault(BluetoothDevice.BOND_NONE)
                    if (bond != BluetoothDevice.BOND_BONDING) _state.value = _state.value.copy(
                        pairing = null,
                        problem = BluetoothProblem.PAIRING_FAILED.takeIf { bond != BluetoothDevice.BOND_BONDED },
                    )
                }
                BluetoothAdapter.ACTION_STATE_CHANGED -> if (access() == BluetoothAccess.ON) bindProfiles()
            }
            refresh()
        }
    }

    fun start() {
        if (observing) return
        val filter = IntentFilter().apply {
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
            addAction(android.bluetooth.BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
            if (Build.VERSION.SDK_INT >= 33) addAction(android.bluetooth.BluetoothLeAudio.ACTION_LE_AUDIO_CONNECTION_STATE_CHANGED)
        }
        val permission = if (Build.VERSION.SDK_INT >= 31) Manifest.permission.BLUETOOTH_CONNECT else Manifest.permission.BLUETOOTH
        ContextCompat.registerReceiver(app, receiver, filter, permission, null, ContextCompat.RECEIVER_EXPORTED)
        observing = true
        if (_state.value.pairing != null && access() == BluetoothAccess.ON) {
            val pairing = _state.value.pairing
            val bond = runCatching { adapter?.getRemoteDevice(pairing)?.bondState }.getOrNull()
            if (bond != BluetoothDevice.BOND_BONDING) _state.value = _state.value.copy(
                pairing = null,
                problem = BluetoothProblem.PAIRING_FAILED.takeIf { bond == BluetoothDevice.BOND_NONE },
            )
        }
        bindProfiles()
        refresh()
    }

    fun stop() {
        cancelDiscovery()
        if (observing) app.unregisterReceiver(receiver)
        observing = false
        profiles.forEach { (profile, proxy) -> runCatching { adapter?.closeProfileProxy(profile, proxy) } }
        profiles.clear()
        requestedProfiles.clear()
        seen.clear()
        _state.value = _state.value.copy(nearby = emptyList(), discovery = BluetoothDiscovery.IDLE)
    }

    fun refreshAccess() {
        bindProfiles()
        refresh()
    }

    private fun bindProfiles() {
        if (!observing || access() != BluetoothAccess.ON) return
        val radio = adapter ?: return
        fun bind(profile: Int) {
            if (requestedProfiles.add(profile) && !runCatching { radio.getProfileProxy(app, listener, profile) }.getOrDefault(false)) {
                requestedProfiles.remove(profile)
            }
        }
        bind(BluetoothProfile.A2DP)
        if (Build.VERSION.SDK_INT >= 33 &&
            runCatching { radio.isLeAudioSupported == BluetoothStatusCodes.FEATURE_SUPPORTED }.getOrDefault(false)
        ) bind(BluetoothProfile.LE_AUDIO)
    }

    fun startDiscovery() {
        if (!observing || discovering || access() != BluetoothAccess.ON) return
        if (!discoveryAllowed()) {
            _state.value = _state.value.copy(problem = BluetoothProblem.DISCOVERY_PERMISSION)
            return
        }
        seen.clear()
        discovering = runCatching { adapter?.startDiscovery() == true }.getOrDefault(false)
        _state.value = _state.value.copy(
            discovery = if (discovering) BluetoothDiscovery.SEARCHING else BluetoothDiscovery.FAILED,
            problem = BluetoothProblem.DISCOVERY_FAILED.takeUnless { discovering },
        )
        refresh()
    }

    fun cancelDiscovery() {
        if (!discovering) return
        discovering = false
        if (discoveryAllowed()) runCatching { adapter?.cancelDiscovery() }
        _state.value = _state.value.copy(discovery = BluetoothDiscovery.IDLE)
    }

    fun pair(id: String) {
        if (!observing || access() != BluetoothAccess.ON || _state.value.pairing != null) return
        val device = seen[id] ?: return
        cancelDiscovery()
        val started = runCatching { device.createBond() }.getOrDefault(false)
        _state.value = _state.value.copy(
            pairing = id.takeIf { started },
            problem = BluetoothProblem.PAIRING_FAILED.takeUnless { started },
        )
        refresh()
    }

    fun openBluetoothSettings(): Boolean = runCatching {
        app.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    }.getOrDefault(false)

    private fun access(): BluetoothAccess {
        val radio = adapter ?: return BluetoothAccess.UNSUPPORTED
        if (!connectionAllowed) return BluetoothAccess.PERMISSION_REQUIRED
        return when (runCatching { radio.state }.getOrNull()) {
            BluetoothAdapter.STATE_ON -> BluetoothAccess.ON
            BluetoothAdapter.STATE_TURNING_ON -> BluetoothAccess.TURNING_ON
            else -> BluetoothAccess.OFF
        }
    }

    private fun refresh() {
        val access = access()
        if (access != BluetoothAccess.ON) {
            discovering = false
            seen.clear()
            _state.value = BluetoothAudioState(access)
            return
        }
        val connected = profiles.values.flatMap { runCatching { it.connectedDevices }.getOrDefault(emptyList()) }
            .mapTo(hashSetOf()) { it.address }
        val bonded = runCatching { adapter?.bondedDevices.orEmpty() }.getOrDefault(emptySet())
        val bondedIds = bonded.mapTo(hashSetOf()) { it.address }
        fun row(device: BluetoothDevice) = BluetoothAudioDevice(
            device.address, runCatching { device.name }.getOrNull()?.takeIf { it.isNotBlank() },
            device.address in connected,
        )
        val current = _state.value
        _state.value = current.copy(
            access = access,
            bonded = bonded.map(::row).sortedWith(compareByDescending<BluetoothAudioDevice> { it.connected }.thenBy { it.name }),
            nearby = seen.values.filter { it.address !in bondedIds }.map(::row).sortedBy { it.name },
            pairing = current.pairing?.takeUnless { it in bondedIds },
        )
    }

    private fun Intent.device(): BluetoothDevice? =
        if (Build.VERSION.SDK_INT >= 33) getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        else @Suppress("DEPRECATION") getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
}
