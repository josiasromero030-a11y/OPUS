package app.podium.feature.settings

import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import app.podium.core.designsystem.component.KeyboardAwayOnLeave
import app.podium.core.designsystem.component.PaperTextField
import app.podium.core.designsystem.component.LocalMiniature
import app.podium.core.designsystem.component.KeyboardAction
import com.mochyy.mochymusic.constants.SYSTEM_DEFAULT
import com.mochyy.mochymusic.i18n.AppLanguage
import com.mochyy.mochymusic.ui.screens.settings.languageOptions
import com.mochyy.mochymusic.ui.screens.settings.languageSearchText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import com.mochyy.mochymusic.R
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import app.podium.core.designsystem.component.FocusList
import app.podium.core.designsystem.component.ListInputEffect
import app.podium.core.designsystem.component.LocalScreenInsets
import app.podium.core.designsystem.component.MenuRow
import app.podium.core.interaction.rememberFocusListState

internal enum class SettingsRow {
    Appearance, PodiumSpace, FullScreen, TitleBarBattery, Keyboard, MusicFolders, Animations, Blur,
    OnlineSources, CustomSources, SkipSilence, Autoplay, Recommendations, AvoidRepeats, Crossfade, Equalizer,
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

private data class LanguageRow(val key: String, val label: String)

@Composable
fun LanguageScreen(repository: DeviceSettingsRepository) {
    val context = LocalContext.current
    val resources = context.resources
    val locale = LocalConfiguration.current.locales[0]
    val selected by produceState<String?>(null, context) {
        value = withContext(Dispatchers.IO) { AppLanguage.selection(context) }
    }
    val options by produceState(initialValue = emptyList<com.mochyy.mochymusic.ui.screens.settings.LanguageOption>(), locale) {
        value = withContext(Dispatchers.Default) { languageOptions(resources.getStringArray(R.array.app_language_tags), locale) }
    }
    var query by rememberSaveable { mutableStateOf("") }
    val needle = languageSearchText(query)
    val systemName = stringResource(R.string.app_language_follow_device)
    val device = AppLanguage.systemLocale(context)
    val search = stringResource(R.string.app_language_search)
    val clear = stringResource(R.string.settings_clear_search)
    val empty = stringResource(R.string.no_results_found)
    val miniature = LocalMiniature.current
    val rows = buildList {
        if (!miniature) add(LanguageRow(":search", search))
        if (!miniature && query.isNotEmpty()) add(LanguageRow(":clear", clear))
        if (needle in languageSearchText(systemName) || needle in languageSearchText(device.getDisplayName(device)) ||
            needle in languageSearchText(device.getDisplayName(locale))) {
            add(LanguageRow(SYSTEM_DEFAULT, systemName))
        }
        options.filter { it.matches(needle) }.forEach { add(LanguageRow(it.tag, it.nativeName)) }
        if (options.isNotEmpty() && none { !it.key.startsWith(':') }) add(LanguageRow(":empty", empty))
    }
    val field = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val focus = rememberFocusListState("languages")
    if (!miniature) {
        KeyboardAwayOnLeave()
        LaunchedEffect(focus) {
            snapshotFlow { focus.focusMoves }.collect { if (it > 0) focusManager.clearFocus() }
        }
    }
    val activate: (Int) -> Unit = { index ->
        rows.getOrNull(index)?.let { row ->
            when (row.key) {
                ":search" -> field.requestFocus()
                ":clear" -> { query = ""; focus.focus(0) }
                ":empty" -> Unit
                else -> {
                    focusManager.clearFocus()
                    repository.setLanguageTag(row.key)
                }
            }
        }
    }
    ListInputEffect(focus, onActivate = activate)
    FocusList(rows, focus, key = { it.key }, contentPadding = LocalScreenInsets.current.listPadding(),
        onActivate = activate, focusable = { it.key != ":empty" }, modifier = Modifier.fillMaxSize()) { row, _, focused ->
        if (row.key == ":search") {
            PaperTextField(query, { query = it }, field, { focusManager.clearFocus() }, search, search, KeyboardAction.SEARCH)
        } else {
            val chosen = selected?.let {
                row.key == it || (!row.key.startsWith(':') && row.key != SYSTEM_DEFAULT && it != SYSTEM_DEFAULT &&
                    Locale.forLanguageTag(row.key) == Locale.forLanguageTag(it))
            } == true
            MenuRow(row.label, focused, selected = chosen, showChevron = false,
                localizeLabel = false, modifier = Modifier.semantics { this.selected = chosen })
        }
    }
}
