package com.mochyy.mochymusic.ui.screens.library

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.mochyy.mochymusic.LocalDatabase
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.importer.FilePlaylistReview
import com.mochyy.mochymusic.importer.InvalidPlaylistFile
import com.mochyy.mochymusic.importer.PlaylistFileFormat
import com.mochyy.mochymusic.importer.PlaylistFileImport
import com.mochyy.mochymusic.ui.component.PopupSheetHandle
import com.mochyy.mochymusic.ui.component.PopupSheetState
import com.mochyy.mochymusic.ui.component.SheetLabel
import com.mochyy.mochymusic.ui.component.SheetPillButton
import com.mochyy.mochymusic.ui.component.SheetTextField
import com.mochyy.mochymusic.ui.component.sheetHandleRoom
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private sealed interface FileImportState {
    data object Pick : FileImportState
    data class Reading(val done: Int = 0, val total: Int = 0) : FileImportState
    data class Review(val result: FilePlaylistReview) : FileImportState
    data class Finished(val added: Int, val omitted: Int) : FileImportState
    data class Error(val message: Int) : FileImportState
}

internal val PlaylistFileFormat.buttonText: Int
    get() = if (this == PlaylistFileFormat.CSV) R.string.opus_import_csv else R.string.opus_import_m3u

internal fun PopupSheetState.showPlaylistFileSheet(format: PlaylistFileFormat) {
    var handle: PopupSheetHandle? = null
    handle = showWithHandle {
        PlaylistFileSheet(format, onClose = { handle?.dismiss() }, onLocked = { handle?.setLocked(it) })
    }
}

@Composable
private fun PlaylistFileSheet(format: PlaylistFileFormat, onClose: () -> Unit, onLocked: (Boolean) -> Unit) {
    val context = LocalContext.current.applicationContext
    val database = LocalDatabase.current
    val importer = remember(context, database) { PlaylistFileImport(context, database) }
    val scope = rememberCoroutineScope()
    var state by remember(format) { mutableStateOf<FileImportState>(FileImportState.Pick) }
    var name by remember(format) { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            state = FileImportState.Reading()
            scope.launch {
                state = try {
                    val review = importer.read(uri, format) { done, total -> state = FileImportState.Reading(done, total) }
                    name = review.name.take(80)
                    FileImportState.Review(review)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: InvalidPlaylistFile) {
                    FileImportState.Error(if (format == PlaylistFileFormat.CSV) R.string.opus_file_invalid_csv else R.string.opus_file_invalid_m3u)
                } catch (_: Exception) {
                    FileImportState.Error(R.string.opus_file_unreadable)
                }
            }
        }
    }

    Column(
        Modifier.fillMaxWidth().padding(top = sheetHandleRoom(), bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(stringResource(format.buttonText), style = MaterialTheme.typography.titleLarge)
        when (val shown = state) {
            FileImportState.Pick -> SheetPillButton(
                stringResource(R.string.opus_file_choose),
                onClick = { picker.launch(format.mimeTypes) },
            )
            is FileImportState.Reading -> Text(
                if (shown.total == 0) stringResource(R.string.opus_file_reading)
                else stringResource(R.string.opus_file_progress, shown.done, shown.total),
            )
            is FileImportState.Error -> {
                Text(stringResource(shown.message), color = MaterialTheme.colorScheme.error)
                SheetPillButton(stringResource(R.string.opus_file_choose), onClick = { picker.launch(format.mimeTypes) })
            }
            is FileImportState.Review -> {
                val result = shown.result
                Text(stringResource(R.string.opus_file_result, result.songs.size, result.skipped.size + result.duplicates))
                if (result.skipped.isNotEmpty()) {
                    LazyColumn(Modifier.heightIn(max = 115.dp)) {
                        items(result.skipped, key = { it.number }) { entry ->
                            Text(
                                stringResource(R.string.opus_file_entry, entry.number, entry.title ?: "—"),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
                if (result.songs.isEmpty()) {
                    Text(stringResource(R.string.opus_file_no_matches))
                    SheetPillButton(stringResource(R.string.opus_file_choose), onClick = { picker.launch(format.mimeTypes) })
                } else {
                    SheetLabel(stringResource(R.string.playlist_name))
                    SheetTextField(
                        value = name,
                        onValueChange = { if (!saving) name = it.take(80) },
                        placeholder = stringResource(R.string.playlist_name),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    )
                    SheetPillButton(
                        stringResource(if (saving) R.string.pc_saving else R.string.import_playlist),
                        enabled = name.isNotBlank() && !saving,
                        onClick = save@{
                            if (saving || name.isBlank()) return@save
                            val playlistName = name.trim()
                            saving = true
                            onLocked(true)
                            scope.launch {
                                try {
                                    val added = importer.save(playlistName, result.songs)
                                    state = FileImportState.Finished(added, result.songs.size - added + result.skipped.size + result.duplicates)
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: Exception) {
                                    state = FileImportState.Error(R.string.opus_file_save_error)
                                } finally {
                                    saving = false
                                    onLocked(false)
                                }
                            }
                        },
                    )
                }
            }
            is FileImportState.Finished -> {
                Text(stringResource(R.string.opus_file_saved, shown.added, shown.omitted))
                if (shown.added == 0) Text(stringResource(R.string.opus_file_no_matches))
            }
        }
        SheetPillButton(
            stringResource(if (state is FileImportState.Finished) R.string.done else R.string.cancel),
            onClick = onClose,
            enabled = !saving,
        )
    }
}
