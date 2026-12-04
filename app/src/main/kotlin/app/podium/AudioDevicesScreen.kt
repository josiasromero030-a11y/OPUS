package app.podium

import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.podium.core.designsystem.component.FocusList
import app.podium.core.designsystem.component.ListInputEffect
import app.podium.core.designsystem.component.LocalModernInterface
import app.podium.core.designsystem.component.LocalScreenInsets
import app.podium.core.designsystem.component.MenuRow
import app.podium.core.designsystem.component.SectionHeader
import app.podium.core.designsystem.i18n.uiText
import app.podium.core.designsystem.symbol.PodiumSymbol
import app.podium.core.designsystem.theme.PodiumTheme
import app.podium.core.designsystem.tonal.ContinuousShape
import app.podium.core.designsystem.type.PodiumText
import app.podium.core.interaction.FocusListState
import app.podium.core.interaction.InputTargetEffect
import app.podium.core.interaction.PodiumInput
import app.podium.core.interaction.WheelButton
import app.podium.core.interaction.WheelContext
import app.podium.core.interaction.rememberPodiumHaptics
import app.podium.player.service.*

internal data class BluetoothControls(
    val state: BluetoothAudioState,
    val onPermission: () -> Unit,
    val onEnable: () -> Unit,
    val onSearch: () -> Unit,
    val onCancel: () -> Unit,
    val onPair: (String) -> Unit,
    val onSettings: () -> Unit,
    val onAppSettings: (() -> Unit)? = null,
)

@Composable
internal fun AudioDevicesRoute(output: AudioOutputMonitor) {
    val context = LocalContext.current
    val bluetooth = remember(context) { BluetoothAudioManager(context) }
    val bluetoothState by bluetooth.state.collectAsStateWithLifecycle()
    val route by output.state.collectAsStateWithLifecycle()
    val devices by output.devices.collectAsStateWithLifecycle()
    val pending by output.pending.collectAsStateWithLifecycle()
    val routeError by output.error.collectAsStateWithLifecycle()
    var notice by remember { mutableStateOf<String?>(null) }
    var denied by remember { mutableStateOf(false) }
    var requestedScan by remember { mutableStateOf(false) }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        bluetooth.refreshAccess()
        denied = grants.values.any { !it }
        notice = if (denied) "Bluetooth permission was denied" else null
        if (requestedScan && bluetooth.discoveryAllowed()) bluetooth.startDiscovery()
        requestedScan = false
    }
    val enable = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        bluetooth.refreshAccess()
        if (result.resultCode != android.app.Activity.RESULT_OK && bluetooth.state.value.access == BluetoothAccess.OFF) {
            notice = "Bluetooth is still off"
        }
    }
    LifecycleStartEffect(bluetooth, output) {
        bluetooth.start()
        output.refresh()
        onStopOrDispose { bluetooth.stop() }
    }
    val problem = when (bluetoothState.problem) {
        BluetoothProblem.DISCOVERY_PERMISSION -> "Allow Bluetooth discovery to find nearby devices"
        BluetoothProblem.DISCOVERY_FAILED -> "Couldn't start device discovery. Check Android settings and try again."
        BluetoothProblem.PAIRING_FAILED -> "Couldn't pair the device. Make it discoverable and try again."
        null -> null
    }
    AudioDevicesScreen(
        route, devices, pending, notice?.let { uiText(it) } ?: problem?.let { uiText(it) } ?: routeError?.let { uiText(it) },
        onSelect = { if (!output.selectDevice(it)) output.openSystemSelector() },
        onMore = { output.openSystemSelector() },
        bluetooth = BluetoothControls(
            bluetoothState,
            onPermission = {
                requestedScan = false
                permissions.launch(bluetooth.connectionPermissions)
            },
            onEnable = {
                notice = null
                if (runCatching { enable.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) }.isFailure) {
                    bluetooth.openBluetoothSettings()
                }
            },
            onSearch = {
                notice = null
                if (bluetooth.discoveryAllowed()) bluetooth.startDiscovery()
                else {
                    requestedScan = true
                    permissions.launch(bluetooth.discoveryPermissions)
                }
            },
            onCancel = bluetooth::cancelDiscovery,
            onPair = { notice = null; bluetooth.pair(it) },
            onSettings = { bluetooth.openBluetoothSettings() },
            onAppSettings = if (denied) {
                {
                    runCatching {
                        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
                    }
                }
            } else null,
        ),
    )
}

private data class DeviceRow(
    val key: String,
    val label: String,
    val detail: String? = null,
    val symbol: PodiumSymbol? = null,
    val selected: Boolean = false,
    val action: (() -> Unit)? = null,
)

/** Podium's output browser. The active route only changes when Android reports a new selection. */
@Composable
internal fun AudioDevicesScreen(
    output: AudioOutputState,
    devices: List<AudioOutputDevice>,
    pending: String?,
    error: String?,
    onSelect: (String) -> Unit,
    onMore: () -> Unit,
    bluetooth: BluetoothControls? = null,
) {
    val colors = PodiumTheme.colors
    val type = PodiumTheme.type
    val modern = LocalModernInterface.current
    val focus = rememberSaveable(saver = FocusListState.Saver) { FocusListState() }
    val rows = buildList {
        if (bluetooth != null) addAll(bluetoothRows(bluetooth))
        if (bluetooth != null) add(DeviceRow("routes", "Audio output"))
        devices.forEach { device ->
            val status = when {
                device.selected -> "En uso"
                device.id == pending -> "Conectando…"
                device.transferable -> "Disponible"
                device.id == "active" && !output.confirmed -> "Estimated output"
                else -> "Gestionar en Android"
            }
            val symbol = when (device.route) {
                AudioRoute.SPEAKER -> PodiumSymbol.Speaker
                AudioRoute.BLUETOOTH -> PodiumSymbol.Bluetooth
                AudioRoute.WIRED -> PodiumSymbol.Headphones
                AudioRoute.OTHER -> PodiumSymbol.AudioOutput
            }
            val action: () -> Unit = when {
                device.selected -> ({})
                device.transferable -> { { onSelect(device.id) } }
                else -> onMore
            }
            add(DeviceRow("route:${device.id}", device.name, status, symbol, device.selected, action))
        }
        add(DeviceRow("system-output", "More devices", "Bluetooth y otras salidas", PodiumSymbol.AudioOutput, action = onMore))
    }
    val wheel = rememberSaveable(saver = DeviceWheelFocus.Saver) { DeviceWheelFocus() }
    val entries = if (modern) emptyList() else remember(rows) {
        var section = "controls"
        rows.mapIndexedNotNull { index, row ->
            if (row.action != null) DeviceWheelFocus.Entry(row.key, section, index)
            else {
                section = row.key
                null
            }
        }
    }
    val activate: (Int) -> Unit = { index ->
        if (!modern) wheel.select(entries, index)
        rows.getOrNull(index)?.action?.invoke()
    }
    if (modern) ListInputEffect(focus, onActivate = activate)
    else {
        val haptics = rememberPodiumHaptics()
        fun applyFocus(index: Int?): Boolean {
            if (index == null || index == focus.focusedIndex) return false
            focus.itemCount = rows.size
            focus.focus(index)
            return true
        }
        SideEffect { applyFocus(wheel.sync(entries)) }
        InputTargetEffect(WheelContext.LIST_FOCUS) { input ->
            when {
                input is PodiumInput.Rotate -> {
                    if (!applyFocus(wheel.move(entries, input.detents))) haptics.boundary()
                    true
                }
                input is PodiumInput.Press && input.button == WheelButton.CENTER -> {
                    val index = wheel.sync(entries)
                    applyFocus(index)
                    if (index != null) activate(index)
                    true
                }
                else -> false
            }
        }
    }
    Column(Modifier.fillMaxSize().padding(LocalScreenInsets.current.listPadding()).padding(horizontal = if (modern) 20.dp else 12.dp)) {
        val shape = ContinuousShape(if (modern) 16.dp else 12.dp)
        Column(Modifier.fillMaxWidth()
            .background(colors.canvasRaised.copy(alpha = 0.85f), shape)
            .border(0.75.dp, colors.separator, shape)
            .padding(if (modern) 16.dp else 9.dp)) {
            val status = when {
                pending != null -> "Conectando…"
                output.confirmed -> "Salida de medios actual"
                else -> "Estimated output"
            }
            PodiumText(uiText(status), type.footnote, colors.labelSecondary)
            Spacer(Modifier.height(3.dp))
            val name = if (output.deviceName.isNullOrBlank()) uiText(output.displayName) else output.displayName
            PodiumText(name, type.rowFocused, colors.labelPrimary, maxLines = 2)
        }
        if (bluetooth == null) SectionHeader(uiText("Dispositivos"), Modifier.padding(top = 8.dp))
        if (error != null) PodiumText(error, type.footnote, colors.labelPrimary,
            Modifier.padding(horizontal = 8.dp, vertical = 6.dp), maxLines = 3)
        FocusList(rows, focus, { it.key }, PaddingValues(0.dp), activate,
            Modifier.fillMaxWidth().weight(1f), paper = false, focusable = { it.action != null }, smoothAcrossSections = !modern) { row, _, focused ->
            val status = row.detail?.let { uiText(it) }
            if (row.action == null) {
                SectionHeader(uiText(row.label), Modifier.padding(top = 6.dp))
            } else Column(Modifier.semantics { if (status != null) stateDescription = status }) {
                val label = if (row.key.startsWith("route:") && row.key != "route:active" ||
                    row.key.startsWith("bluetooth-device:") && row.label != "Unnamed device") row.label else uiText(row.label)
                MenuRow(label, focused, selected = row.selected, leading = row.symbol,
                    showChevron = row.key == "system-output" || row.key == "bluetooth-settings", localizeLabel = false)
                if (status != null) PodiumText(status, type.footnote, colors.labelSecondary,
                    Modifier.padding(start = 52.dp, end = 10.dp, bottom = if (modern) 8.dp else 4.dp), maxLines = 2)
            }
        }
    }
}

private fun bluetoothRows(controls: BluetoothControls): List<DeviceRow> = buildList {
    val state = controls.state
    val detail = when (state.access) {
        BluetoothAccess.UNSUPPORTED -> "Bluetooth unavailable on this device"
        BluetoothAccess.PERMISSION_REQUIRED -> "Allow access to nearby devices"
        BluetoothAccess.OFF -> "Turn on Bluetooth"
        BluetoothAccess.TURNING_ON -> "Turning on Bluetooth…"
        BluetoothAccess.ON -> "Bluetooth is on"
    }
    val toggle: () -> Unit = when (state.access) {
        BluetoothAccess.PERMISSION_REQUIRED -> controls.onPermission
        BluetoothAccess.OFF -> controls.onEnable
        BluetoothAccess.ON -> controls.onSettings
        else -> ({})
    }
    add(DeviceRow("bluetooth", "Bluetooth", detail, PodiumSymbol.Bluetooth, action = toggle))
    if (controls.onAppSettings != null && state.access != BluetoothAccess.UNSUPPORTED) {
        add(DeviceRow("app-settings", "Manage app permissions", symbol = PodiumSymbol.AudioOutput, action = controls.onAppSettings))
    }
    if (state.access == BluetoothAccess.ON) {
        val scanning = state.discovery == BluetoothDiscovery.SEARCHING
        add(DeviceRow(
            "scan", if (scanning) "Stop searching" else "Find nearby devices",
            when (state.discovery) {
                BluetoothDiscovery.SEARCHING -> "Searching nearby…"
                BluetoothDiscovery.COMPLETE -> "No nearby devices found".takeIf { state.nearby.isEmpty() }
                else -> null
            },
            PodiumSymbol.Search, action = if (scanning) controls.onCancel else controls.onSearch,
        ))
        if (state.bonded.isNotEmpty()) add(DeviceRow("bonded", "Paired devices"))
        for (device in state.bonded) {
            add(DeviceRow(
                "bluetooth-device:${device.id}", device.name ?: "Unnamed device",
                if (device.connected) "Connected for audio" else "Paired",
                PodiumSymbol.Headphones, action = controls.onSettings,
            ))
        }
        if (state.nearby.isNotEmpty()) add(DeviceRow("nearby", "Nearby devices"))
        for (device in state.nearby) {
            val pairing = state.pairing == device.id
            add(DeviceRow(
                "bluetooth-device:${device.id}", device.name ?: "Unnamed device",
                if (pairing) "Pairing…" else "Pair device", PodiumSymbol.Bluetooth,
                action = { if (state.pairing == null) controls.onPair(device.id) },
            ))
        }
        add(DeviceRow("bluetooth-settings", "Bluetooth settings", symbol = PodiumSymbol.Bluetooth, action = controls.onSettings))
    }
}
