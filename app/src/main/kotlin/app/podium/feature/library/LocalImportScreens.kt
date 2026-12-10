package app.podium.feature.library

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.podium.core.designsystem.component.FocusList
import app.podium.core.designsystem.component.KeyboardAction
import app.podium.core.designsystem.component.KeyboardAwayOnLeave
import app.podium.core.designsystem.component.ListInputEffect
import app.podium.core.designsystem.component.LoadingScreen
import app.podium.core.designsystem.component.LocalScreenInsets
import app.podium.core.designsystem.component.MenuRow
import app.podium.core.designsystem.component.PaperTextField
import app.podium.core.designsystem.component.ProgressBar
import app.podium.core.designsystem.component.TrackRow
import app.podium.core.designsystem.theme.PodiumTheme
import app.podium.core.designsystem.type.PodiumText
import app.podium.core.interaction.rememberFocusListState
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.importer.DeviceSong
import com.mochyy.mochymusic.models.TransferItem
import com.mochyy.mochymusic.models.TransferState
import com.mochyy.mochymusic.ui.component.TopToaster
import com.mochyy.mochymusic.ui.screens.library.PickerSelection
import com.mochyy.mochymusic.viewmodels.DeviceScan
import com.mochyy.mochymusic.viewmodels.LibraryImportViewModel
import kotlin.math.roundToInt

private sealed interface ScanRow {
    val key: String

    enum class Command : ScanRow {
        Search, SelectAll, Add, Empty;
        override val key: String get() = name
    }

    data class Song(val song: DeviceSong) : ScanRow {
        override val key: String get() = song.uri.toString()
    }
}

private sealed interface ImportRow {
    val key: String

    enum class Command : ImportRow {
        Done, CreatePlaylist;
        override val key: String get() = name
    }

    data class Song(val item: TransferItem) : ImportRow {
        override val key: String get() = item.key
    }
}

@Composable
internal fun LocalScanScreen(
    importer: LibraryImportViewModel,
    onDone: () -> Unit,
    onImport: () -> Unit,
) {
    val scan by importer.scan.collectAsStateWithLifecycle()
    // The restored destination can outlive the process that started its scan.
    LaunchedEffect(importer) {
        if (importer.scan.value == DeviceScan.Idle) importer.scanDevice()
    }
    val songs = (scan as? DeviceScan.Found)?.songs
    if (songs == null) {
        LoadingScreen(stringResource(R.string.lib_picker_looking))
        return
    }

    val keys = remember(songs) { songs.mapTo(HashSet()) { it.uri.toString() } }
    val selection = remember { PickerSelection().apply { this.keys = keys } }
    LaunchedEffect(keys) { selection.keys = selection.keys.intersect(keys) }
    var query by rememberSaveable { mutableStateOf("") }
    val search = stringResource(R.string.lib_songs_search)
    val cardLabel = stringResource(R.string.storage_place_card)
    val visibleSongs = remember(songs, query, cardLabel) {
        val term = query.trim()
        if (term.isEmpty()) songs
        else songs.filter { song ->
            song.title.contains(term, ignoreCase = true) ||
                song.artist?.contains(term, ignoreCase = true) == true ||
                (song.onSdCard && cardLabel.contains(term, ignoreCase = true))
        }
    }
    val rows = remember(songs, visibleSongs) {
        buildList<ScanRow> {
            if (songs.isNotEmpty()) {
                add(ScanRow.Command.Search)
                add(ScanRow.Command.SelectAll)
            }
            add(ScanRow.Command.Add)
            if (visibleSongs.isEmpty()) add(ScanRow.Command.Empty) else visibleSongs.mapTo(this) { ScanRow.Song(it) }
        }
    }
    val focus = rememberFocusListState("local-scan")
    val searchFocus = remember { FocusRequester() }
    var requestSearch by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    KeyboardAwayOnLeave()
    val stillRunning = stringResource(R.string.lib_import_still_running)
    val activate: (Int) -> Unit = { index ->
        when (val row = rows.getOrNull(index)) {
            ScanRow.Command.Search -> requestSearch = true
            ScanRow.Command.SelectAll -> selection.keys = if (selection.keys == keys) emptySet() else keys
            ScanRow.Command.Add -> {
                val picked = songs.filter { it.uri.toString() in selection.keys }
                if (picked.isEmpty()) onDone()
                else {
                    if (!importer.importDeviceSongs(picked)) {
                        TopToaster.show(stillRunning, iconRes = R.drawable.podium_library)
                    }
                    onImport()
                }
            }
            is ScanRow.Song -> selection.toggle(row.key)
            else -> Unit
        }
    }
    ListInputEffect(focus, onActivate = activate)
    val count = selection.keys.size
    FocusList(
        items = rows,
        state = focus,
        key = ScanRow::key,
        contentPadding = LocalScreenInsets.current.listPadding(),
        onActivate = activate,
        focusable = { it != ScanRow.Command.Empty },
        modifier = Modifier.fillMaxSize(),
    ) { row, _, focused ->
        when (row) {
            ScanRow.Command.Search -> {
                PaperTextField(
                    query, { query = it }, searchFocus,
                    onDone = { focusManager.clearFocus() },
                    placeholder = search, description = search, action = KeyboardAction.SEARCH,
                )
                LaunchedEffect(requestSearch) {
                    if (requestSearch) {
                        searchFocus.requestFocus()
                        keyboard?.show()
                        requestSearch = false
                    }
                }
            }
            ScanRow.Command.SelectAll -> MenuRow(
                stringResource(if (selection.keys == keys) R.string.lib_picker_select_none else R.string.lib_picker_select_all),
                focused, showChevron = false, localizeLabel = false, wrapText = true,
            )
            ScanRow.Command.Add -> MenuRow(
                if (count == 0) stringResource(R.string.lib_picker_done)
                else pluralStringResource(R.plurals.lib_picker_add_songs, count, count),
                focused, showChevron = false, localizeLabel = false, wrapText = true,
            )
            ScanRow.Command.Empty -> MenuRow(
                if (songs.isEmpty()) stringResource(R.string.lib_picker_all_in_library)
                else stringResource(R.string.lib_picker_nothing_matches, query.trim()),
                focused = false, showChevron = false, localizeLabel = false, wrapText = true,
            )
            is ScanRow.Song -> {
                val selected = row.key in selection.keys
                TrackRow(
                    title = row.song.title,
                    subtitle = listOfNotNull(row.song.artist, cardLabel.takeIf { row.song.onSdCard }).joinToString(" · "),
                    focused = focused,
                    artworkUri = row.song.artworkUri,
                    modifier = Modifier.semantics { toggleableState = if (selected) ToggleableState.On else ToggleableState.Off },
                    trailing = if (selected) "✓" else "○",
                )
            }
        }
    }
}

@Composable
internal fun LocalImportProgressScreen(
    importer: LibraryImportViewModel,
    onDone: () -> Unit,
    onCreate: () -> Unit,
) {
    val batch by importer.localImports.collectAsStateWithLifecycle()
    val insets = LocalScreenInsets.current
    val focus = rememberFocusListState("local-import-progress")
    val finished = !batch.isRunning && batch.doneCount > 0
    val items = batch.items
    val rows = remember(items, finished) {
        buildList<ImportRow> {
            add(ImportRow.Command.Done)
            if (finished) add(ImportRow.Command.CreatePlaylist)
            items.mapTo(this) { ImportRow.Song(it) }
        }
    }
    val activate: (Int) -> Unit = { index ->
        when (rows.getOrNull(index)) {
            ImportRow.Command.Done -> onDone()
            ImportRow.Command.CreatePlaylist -> onCreate()
            else -> Unit
        }
    }
    ListInputEffect(focus, onActivate = activate)
    Column(Modifier.fillMaxSize().padding(top = insets.top, bottom = insets.bottom)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)) {
            val count = if (batch.isEmpty) stringResource(R.string.lib_transfer_import_idle)
            else stringResource(R.string.lib_transfer_n_of_m, batch.doneCount, items.size)
            PodiumText(
                if (batch.isEmpty) count else "$count · ${(batch.fraction * 100).roundToInt()}%",
                PodiumTheme.type.caption, PodiumTheme.colors.labelPrimary, maxLines = Int.MAX_VALUE,
            )
            if (!batch.isEmpty) {
                ProgressBar({ batch.fraction }, batch.isRunning, Modifier.fillMaxWidth().padding(top = 5.dp))
            }
        }
        FocusList(
            items = rows,
            state = focus,
            key = ImportRow::key,
            contentPadding = PaddingValues(),
            onActivate = activate,
            modifier = Modifier.fillMaxSize(),
        ) { row, _, focused ->
            when (row) {
                ImportRow.Command.Done -> MenuRow(stringResource(R.string.lib_picker_done), focused, showChevron = false, localizeLabel = false)
                ImportRow.Command.CreatePlaylist -> MenuRow(stringResource(R.string.lib_transfer_create_playlist), focused, localizeLabel = false, wrapText = true)
                is ImportRow.Song -> TrackRow(
                    row.item.title, row.item.subtitle.orEmpty(), focused, row.item.artworkUrl,
                    trailing = when (row.item.state) {
                        TransferState.Done -> "✓"
                        TransferState.Failed -> "!"
                        TransferState.Waiting -> "…"
                        TransferState.Running -> "${(row.item.progress * 100).roundToInt()}%"
                    },
                    note = if (row.item.state == TransferState.Failed) stringResource(R.string.lib_transfer_failed) else null,
                )
            }
        }
    }
}
