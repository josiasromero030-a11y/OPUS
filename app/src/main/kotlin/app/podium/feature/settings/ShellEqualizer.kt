package app.podium.feature.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.podium.core.designsystem.component.FlatFocusShape
import app.podium.core.designsystem.component.FocusList
import app.podium.core.designsystem.component.ListInputEffect
import app.podium.core.designsystem.component.LocalOverlayHost
import app.podium.core.designsystem.component.LocalScreenInsets
import app.podium.core.designsystem.component.MenuAction
import app.podium.core.designsystem.component.MenuRow
import app.podium.core.designsystem.component.MenuSpec
import app.podium.core.designsystem.i18n.uiText
import app.podium.core.designsystem.theme.PodiumTheme
import app.podium.core.designsystem.theme.Spacing
import app.podium.core.designsystem.tonal.ContinuousShape
import app.podium.core.designsystem.type.PodiumText
import app.podium.core.interaction.InputTargetEffect
import app.podium.core.interaction.PodiumInput
import app.podium.core.interaction.WheelButton
import app.podium.core.interaction.WheelContext
import app.podium.core.interaction.rememberFocusListState
import app.podium.core.interaction.rememberPodiumHaptics
import app.podium.player.api.EqualizerMode
import app.podium.player.api.EqualizerPreset
import app.podium.player.api.EqualizerSettings
import app.podium.player.api.SoundEffect
import kotlin.math.roundToInt

private sealed interface EqualizerRow {
    data object Power : EqualizerRow
    data object Availability : EqualizerRow
    data object Modes : EqualizerRow
    data class Band(val index: Int) : EqualizerRow
    data object Preset : EqualizerRow
    data object Effect : EqualizerRow
    data object Reset : EqualizerRow
}

private val GainLimit = EqualizerSettings.MAX_GAIN_DB
private val BlueLed = Color(0xFF6DBEFF)
private val DayBlueLed = Color(0xFF1765A3)

@Composable
fun ShellEqualizerScreen(repository: DeviceSettingsRepository, available: Boolean, sampleRateHz: Int?) {
    val effects by repository.effects.collectAsStateWithLifecycle()
    val eq = effects.equalizer
    val overlay = LocalOverlayHost.current
    val haptics = rememberPodiumHaptics()
    val focus = rememberFocusListState("shell-equalizer")
    var editing by remember(eq.mode, eq.enabled, available) { mutableStateOf<Int?>(null) }
    val rows = buildList {
        add(EqualizerRow.Power)
        if (!available) add(EqualizerRow.Availability)
        add(EqualizerRow.Modes)
        addAll(eq.gainsDb.indices.map(EqualizerRow::Band))
        add(EqualizerRow.Preset)
        add(EqualizerRow.Effect)
        add(EqualizerRow.Reset)
    }
    val colors = PodiumTheme.colors
    val blue = if (colors.isDark) BlueLed else DayBlueLed

    fun canAdjust(index: Int) = available && eq.enabled && eq.mode.supportsBand(index, sampleRateHz)

    fun writeGain(index: Int, gain: Float) {
        val current = repository.effects.value.equalizer
        if (!canAdjust(index) || current.mode != eq.mode) return
        val next = current.withGain(index, gain.roundToInt().toFloat())
        if (next == current) haptics.boundary() else {
            repository.setEqualizer(next)
            haptics.step()
        }
    }

    val activate: (Int) -> Unit = { index ->
        val row = rows.getOrNull(index)
        when {
            row == null || row == EqualizerRow.Availability -> Unit
            !available -> haptics.reject()
            else -> when (row) {
                EqualizerRow.Power -> {
                    val current = repository.effects.value.equalizer
                    haptics.toggle(!current.enabled)
                    repository.setEqualizer(current.copy(enabled = !current.enabled))
                }
                EqualizerRow.Modes -> overlay.show(MenuSpec("Equaliser", EqualizerMode.entries.map { mode ->
                    MenuAction(modeLabel(mode)) { repository.setEqualizerMode(mode) }
                }))
                is EqualizerRow.Band -> if (canAdjust(row.index)) {
                    haptics.confirm()
                    editing = row.index.takeUnless { editing == it }
                } else haptics.reject()
                EqualizerRow.Preset -> overlay.show(MenuSpec("Preset",
                    EqualizerPreset.entries.filter { it != EqualizerPreset.CUSTOM }.map { preset ->
                        MenuAction(preset.label) {
                            repository.setEqualizer(repository.effects.value.equalizer.withPreset(preset))
                        }
                    },
                ))
                EqualizerRow.Effect -> overlay.show(MenuSpec("Effect",
                    SoundEffect.entries.map { effect -> MenuAction(effect.label) { repository.setSoundEffect(effect) } },
                ))
                EqualizerRow.Reset -> {
                    val current = repository.effects.value.equalizer
                    repository.setEqualizer(current.withPreset(EqualizerPreset.FLAT))
                    haptics.confirm()
                }
                EqualizerRow.Availability -> Unit
            }
        }
    }
    val band = editing
    if (band == null) {
        ListInputEffect(focus, onActivate = activate)
    } else {
        InputTargetEffect(WheelContext.VOLUME) { input ->
            when {
                input is PodiumInput.Rotate -> {
                    repository.effects.value.equalizer.gainsDb.getOrNull(band)?.let { gain ->
                        writeGain(band, gain + input.detents * EqualizerSettings.STEP_DB)
                    }
                    true
                }
                input is PodiumInput.Press && input.button in listOf(WheelButton.CENTER, WheelButton.MENU) -> {
                    editing = null
                    haptics.confirm()
                    true
                }
                else -> false
            }
        }
    }

    FocusList(
        items = rows,
        state = focus,
        key = { it.toString() },
        contentPadding = LocalScreenInsets.current.listPadding(extraTop = 4.dp),
        onActivate = { if (rows.getOrNull(it) !is EqualizerRow.Band) editing = null; activate(it) },
        focusable = { it != EqualizerRow.Availability },
        modifier = Modifier.fillMaxSize().padding(horizontal = Spacing.edge),
        paper = false,
        flatFocusShape = { if (it == EqualizerRow.Modes) FlatFocusShape(6.dp, 4.dp, 8.dp) else null },
    ) { row, _, focused ->
        when (row) {
            EqualizerRow.Power -> MenuRow("Equaliser", focused, value = if (eq.enabled) "On" else "Off",
                enabled = available, showChevron = false)
            EqualizerRow.Availability -> PodiumText(uiText("Equalisation applies to audio played by Podium."),
                PodiumTheme.type.footnote, colors.labelSecondary, Modifier.padding(8.dp), maxLines = 3)
            EqualizerRow.Modes -> Row(
                Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp).padding(2.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                EqualizerMode.entries.forEach { mode ->
                    val selected = eq.mode == mode
                    val shape = ContinuousShape(8.dp)
                    Row(
                        Modifier.weight(1f).heightIn(min = 34.dp)
                            .background(if (selected) blue.copy(alpha = .16f) else colors.canvasRaised, shape)
                            .border(1.dp, if (selected) blue.copy(alpha = .62f) else colors.separator, shape)
                            .clickable(enabled = available, role = Role.Button) {
                                editing = null
                                repository.setEqualizerMode(mode)
                                haptics.confirm()
                            }.padding(horizontal = 2.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PodiumText(uiText(modeLabel(mode)), PodiumTheme.type.footnote,
                            if (selected && !colors.isDark) blue else colors.labelPrimary)
                    }
                }
            }
            is EqualizerRow.Band -> {
                val supported = eq.mode.supportsBand(row.index, sampleRateHz)
                val label = if (eq.mode == EqualizerMode.BASIC) uiText(listOf("Bass", "Midrange", "Treble")[row.index])
                    else bandLabel(row.index, eq.mode)
                SegmentBand(label, bandLabel(row.index, eq.mode), eq.gainsDb[row.index], blue,
                    focused, editing == row.index, canAdjust(row.index), supported,
                    { writeGain(row.index, it) })
            }
            EqualizerRow.Preset -> MenuRow("Preset", focused, value = eq.preset.label, enabled = available, showChevron = false)
            EqualizerRow.Effect -> MenuRow("Effect", focused, value = effects.sound.label, enabled = available, showChevron = false)
            EqualizerRow.Reset -> MenuRow("Reset equaliser", focused, enabled = available, showChevron = false)
        }
    }
}

private fun modeLabel(mode: EqualizerMode) = "${mode.frequenciesHz.size} bands"

@Composable
private fun SegmentBand(
    name: String, frequency: String, gain: Float, blue: Color, focused: Boolean, editing: Boolean,
    canAdjust: Boolean, supported: Boolean, update: (Float) -> Unit,
) {
    val colors = PodiumTheme.colors
    val type = PodiumTheme.type
    val shape = ContinuousShape(9.dp)
    val gainText = if (supported) gainLabel(gain) else uiText("Unavailable")
    val onGain by rememberUpdatedState(update)
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 3.dp)
            .background(if (editing) blue.copy(alpha = .13f) else colors.canvasRaised, shape)
            .border(1.dp, if (focused || editing) blue.copy(alpha = if (editing) 1f else .64f) else colors.separator, shape)
            .semantics {
                if (canAdjust) {
                    progressBarRangeInfo = ProgressBarRangeInfo(gain, -GainLimit..GainLimit, (2 * GainLimit).toInt() - 1)
                    setProgress { update(it); true }
                }
            }.padding(horizontal = 9.dp, vertical = 5.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            PodiumText(name, type.body, colors.labelPrimary)
            PodiumText(gainText, type.caption, if (canAdjust) blue else colors.labelSecondary)
        }
        val dim = if (colors.isDark) blue.copy(alpha = .17f) else blue.copy(alpha = .20f)
        Canvas(Modifier.fillMaxWidth().padding(vertical = 3.dp).height(10.dp).pointerInput(canAdjust) {
            if (canAdjust) detectTapGestures { tap ->
                onGain((tap.x / size.width.coerceAtLeast(1) * 2f - 1f) * GainLimit)
            }
        }) {
            val segments = GainLimit.toInt()
            val cells = segments * 2
            val cell = size.width / cells
            val height = size.height
            val lit = if (canAdjust) gain.roundToInt() else 0
            for (i in 0 until cells) {
                val step = i - segments
                val active = if (lit < 0) step in lit until 0 else step in 0 until lit
                drawRoundRect(if (active) blue else dim, Offset(i * cell, 0f), Size(cell * .72f, height), CornerRadius(1.4.dp.toPx()))
            }
            drawLine(colors.labelSecondary, Offset(size.width / 2f - cell * .12f, 0f),
                Offset(size.width / 2f - cell * .12f, height), strokeWidth = 1.dp.toPx())
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            PodiumText(if (frequency == name) "" else frequency, type.caption, colors.labelSecondary)
            PodiumText("−${GainLimit.toInt()}    0    +${GainLimit.toInt()}", type.caption, colors.labelSecondary)
        }
    }
}
