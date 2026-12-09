package app.podium.feature.settings

import androidx.compose.ui.platform.LocalContext
import com.mochyy.mochymusic.R
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.podium.core.designsystem.component.FocusList
import app.podium.core.designsystem.component.ListInputEffect
import app.podium.core.designsystem.component.LocalScreenInsets
import app.podium.core.designsystem.component.MenuRow
import app.podium.core.designsystem.i18n.AppLanguage
import app.podium.core.interaction.FocusListState
import app.podium.core.interaction.rememberFocusListState

internal enum class SettingsRow {
    Appearance, PodiumSpace, FullScreen, TitleBarBattery, Keyboard, MusicFolders, Animations, Blur,
    OnlineSources, CustomSources, Autoplay, Recommendations, AvoidRepeats, Crossfade, Equalizer,
    SleepTimer, OnlineLyrics, LyricsCredit, Haptics, Clicks, StartupSound, SoftwareUpdate, Language, Tutorial, OriginalProject, ModifiedProject, ModifiedCredit, AlbumDiagnostics,
}

/** Each existing setting has exactly one home; routes and preference keys remain unchanged. */
enum class SettingsGroup(val title: String, internal val rows: List<SettingsRow>) {
    DISPLAY_CONTROLS("Display and controls", listOf(SettingsRow.Appearance, SettingsRow.FullScreen,
        SettingsRow.TitleBarBattery, SettingsRow.Keyboard, SettingsRow.Animations, SettingsRow.Blur, SettingsRow.PodiumSpace)),
    PLAYBACK("Playback", listOf(SettingsRow.Crossfade, SettingsRow.Autoplay, SettingsRow.Recommendations,
        SettingsRow.AvoidRepeats, SettingsRow.SleepTimer)),
    MUSIC_ACCOUNTS("Music and accounts", listOf(SettingsRow.MusicFolders, SettingsRow.OnlineSources,
        SettingsRow.CustomSources, SettingsRow.OnlineLyrics, SettingsRow.LyricsCredit)),
    SOUND_FEEDBACK("Sound and feedback", listOf(SettingsRow.Equalizer, SettingsRow.Haptics, SettingsRow.Clicks)),
    SHELL_SOUND_RESPONSE("Sound and feedback", listOf(SettingsRow.StartupSound, SettingsRow.Haptics, SettingsRow.Clicks)),
    SYSTEM("System", listOf(SettingsRow.Language, SettingsRow.Tutorial, SettingsRow.SoftwareUpdate,
        SettingsRow.OriginalProject, SettingsRow.ModifiedProject, SettingsRow.ModifiedCredit)),
}

@Composable
internal fun SettingsGroupsScreen(onGroup: (SettingsGroup) -> Unit) {
    val rows = SettingsGroup.entries.filterNot { it == SettingsGroup.SHELL_SOUND_RESPONSE }
    val focus = rememberFocusListState("settings-groups")
    val activate: (Int) -> Unit = { rows.getOrNull(it)?.let(onGroup) }
    ListInputEffect(focus, onActivate = activate)
    FocusList(rows, focus, key = { it }, contentPadding = LocalScreenInsets.current.listPadding(),
        onActivate = activate, modifier = Modifier.fillMaxSize()) { group, _, focused ->
        MenuRow(group.title, focused)
    }
}

@Composable
fun LanguageScreen(repository: DeviceSettingsRepository) {
    val selected by repository.language.collectAsStateWithLifecycle()
    val resources = LocalContext.current.resources
    val rows = remember(resources) { resources.getStringArray(R.array.app_language_tags).map(AppLanguage::restore) }
    val focus = remember { FocusListState(initialIndex = rows.indexOfFirst { it.tag == selected.tag }.coerceAtLeast(0)) }
    val activate: (Int) -> Unit = { rows.getOrNull(it)?.let(repository::setLanguage) }
    ListInputEffect(focus, onActivate = activate)
    FocusList(rows, focus, key = { it.tag }, contentPadding = LocalScreenInsets.current.listPadding(),
        onActivate = activate, modifier = Modifier.fillMaxSize()) { language, _, focused ->
        MenuRow(language.nativeName, focused, selected = language.tag == selected.tag, showChevron = false,
            localizeLabel = false, modifier = Modifier.semantics { this.selected = language.tag == selected.tag })
    }
}
