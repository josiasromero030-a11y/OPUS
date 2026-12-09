package app.podium.feature.settings

import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxSize
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.podium.core.designsystem.component.*
import app.podium.core.interaction.rememberFocusListState
import app.podium.core.designsystem.shell.ShellPlaybackLayout
import androidx.compose.ui.res.stringResource
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.constants.AudioNormalizationKey
import com.mochyy.mochymusic.utils.rememberPreference

internal data class ShellSetting(
    val label: String,
    val value: String? = null,
    val enabled: Boolean = true,
    val showChevron: Boolean = true,
    val wrapText: Boolean = false,
    val localize: Boolean = true,
    val action: () -> Unit,
)
@Composable
internal fun ShellSettingsMenu(key: String, rows: List<ShellSetting>) {
    val focus = rememberFocusListState(key)
    val activate: (Int) -> Unit = { rows.getOrNull(it)?.takeIf { it.enabled }?.action?.invoke() }
    ListInputEffect(focus, onActivate = activate)
    FocusList(rows, focus, key = { it.label }, contentPadding = LocalScreenInsets.current.listPadding(), onActivate = activate, modifier = Modifier.fillMaxSize()) { row, _, selected ->
        MenuRow(row.label, selected, value = row.value, enabled = row.enabled, showChevron = row.showChevron, wrapText = row.wrapText, localizeLabel = row.localize)
    }
}
@Composable
internal fun ShellSettingsRoot(onGroup: (SettingsGroup) -> Unit, onAppearance: () -> Unit) = ShellSettingsMenu("shell-settings-root", listOf(
    ShellSetting(stringResource(R.string.opus_vintage_customization), localize = false, action = onAppearance),
    ShellSetting("Controls") { onGroup(SettingsGroup.DISPLAY_CONTROLS) },
    ShellSetting("Playback") { onGroup(SettingsGroup.PLAYBACK) },
    ShellSetting("Audio") { onGroup(SettingsGroup.SOUND_FEEDBACK) },
    ShellSetting("Music and accounts") { onGroup(SettingsGroup.MUSIC_ACCOUNTS) },
    ShellSetting("System") { onGroup(SettingsGroup.SYSTEM) },
))
@Composable
internal fun ShellControls(repository: DeviceSettingsRepository, onVolume: () -> Unit, onFeedback: () -> Unit) {
    val full by repository.immersive.collectAsStateWithLifecycle()
    val battery by repository.titleBarBattery.collectAsStateWithLifecycle()
    val keyboard by repository.podiumKeyboard.collectAsStateWithLifecycle()
    ShellSettingsMenu("shell-controls", listOf(
        ShellSetting("Volume design", action = onVolume),
        ShellSetting("Full screen", if (full) "On" else "Off") { repository.setImmersive(!full) },
        ShellSetting("Display indicators", if (!full) "Full screen only" else if (battery) "Shown" else "Hidden", full, wrapText = !full) { repository.setTitleBarBattery(!battery) },
        ShellSetting("Keyboard", if (keyboard) "Podium" else "Phone") { repository.setPodiumKeyboard(!keyboard) },
        ShellSetting("Sound and feedback", action = onFeedback),
    ))
}
@Composable
internal fun ShellAudio(equalizer: () -> Unit, output: () -> Unit) {
    val (normalization, setNormalization) = rememberPreference(AudioNormalizationKey, defaultValue = true)
    ShellSettingsMenu("shell-audio", listOf(
        ShellSetting("Equaliser", action = equalizer),
        ShellSetting("Devices and output", action = output),
        ShellSetting(stringResource(R.string.audio_normalization), if (normalization) "On" else "Off",
            showChevron = false, wrapText = true, localize = false) { setNormalization(!normalization) },
    ))
}
@Composable
fun ShellLyricsSettings(repository: DeviceSettingsRepository, font: () -> Unit, theme: () -> Unit) {
    val a by repository.appearance.collectAsStateWithLifecycle()
    ShellSettingsMenu("shell-lyrics", listOf(
        ShellSetting("Lyrics font", a.screen.lyricsFont.label, wrapText = true, action = font),
        ShellSetting("Lyrics theme", a.screen.lyricsTheme.label, action = theme),
        ShellSetting("Lyrics background", a.screen.lyricsBackground.label) { val all = app.podium.core.designsystem.theme.LyricsBackground.entries; repository.setAppearance(a.copy(screen = a.screen.copy(lyricsBackground = all[(a.screen.lyricsBackground.ordinal + 1) % all.size]))) },
    ))
}

@Composable
fun ShellPlaybackSettings(repository: DeviceSettingsRepository) {
    val layout by repository.shellPlaybackLayout.collectAsStateWithLifecycle()
    val spectrum by repository.nostalgicNowPlaying.collectAsStateWithLifecycle()
    val overlay = LocalOverlayHost.current
    ShellSettingsMenu("shell-playing-design", listOf(
        ShellSetting("Playback layout", layout.label, wrapText = true) {
            overlay.show(MenuSpec("Playback layout", ShellPlaybackLayout.entries.map { choice ->
                MenuAction(choice.label, note = "Selected layout".takeIf { choice == layout }) {
                    repository.setShellPlaybackLayout(choice)
                }
            }))
        },
        ShellSetting("Visualizer and controls", if (spectrum) "Spectrum" else "New", showChevron = false, wrapText = true) {
            repository.setNostalgicNowPlaying(!spectrum)
        },
    ))
}
