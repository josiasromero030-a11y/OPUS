package com.mochyy.mochymusic.ui.menu

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import com.mochyy.mochymusic.LocalDatabase
import com.mochyy.mochymusic.LocalSyncUtils
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.db.CollectionSelection
import com.mochyy.mochymusic.db.entities.Song
import com.mochyy.mochymusic.ui.component.CreatePlaylistDialog
import com.mochyy.mochymusic.ui.component.DefaultDialog
import com.mochyy.mochymusic.ui.component.PopupSheetHandle
import com.mochyy.mochymusic.ui.component.PopupSheetState
import com.mochyy.mochymusic.ui.component.SheetIcon
import com.mochyy.mochymusic.ui.component.SheetOptionRow
import com.mochyy.mochymusic.ui.component.TopToaster
import com.mochyy.mochymusic.viewmodels.PlaylistsViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal fun PopupSheetState.showCollectionSelectionMenu(
    songs: List<Song>,
    navController: NavController,
    playlistId: String? = null,
    entries: Set<Long> = emptySet(),
    onClear: () -> Unit,
) {
    if (songs.isEmpty()) return
    var sheet: PopupSheetHandle? = null
    sheet = showWithHandle {
        CollectionSelectionMenu(songs, navController, playlistId, entries, onClear, onDismiss = { sheet?.dismiss() })
    }
}

@Composable
private fun CollectionSelectionMenu(
    songs: List<Song>,
    navController: NavController,
    playlistId: String?,
    entries: Set<Long>,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val database = LocalDatabase.current
    val sync = LocalSyncUtils.current
    val operations = remember(database, sync) { CollectionSelection(database, sync) }
    val scope = rememberCoroutineScope()
    val ids = remember(songs) { songs.map { it.id } }
    val count = stringResource(R.string.pc_mode_n_selected, songs.size)
    val remove = stringResource(if (playlistId == null) R.string.action_remove_like else R.string.remove_from_playlist)
    var confirming by remember { mutableStateOf(false) }
    var copying by remember { mutableStateOf(false) }
    var creating by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    fun finish() {
        onClear()
        onDismiss()
    }

    fun runOperation(operation: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                operation()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                TopToaster.show(context.getString(R.string.error_title), iconRes = R.drawable.playlist_add)
            } finally {
                busy = false
            }
        }
    }

    if (copying) {
        androidx.activity.compose.BackHandler { if (!busy) copying = false }
        val model = hiltViewModel<PlaylistsViewModel>()
        val all = model.allPlaylists.collectAsState()
        val eligible = remember(all, playlistId) {
            derivedStateOf { all.value.filter { it.id != playlistId && it.playlist.isEditable && it.playlist.browseId == null } }
        }
        if (busy) Text(stringResource(R.string.pc_loading), modifier = Modifier.padding(16.dp))
        else AddToPlaylistContent(eligible) { destination ->
            runOperation {
                val added = operations.copyTo(destination.id, ids)
                val message = if (added > 0) context.getString(R.string.import_progress_added_to, destination.playlist.name)
                    else context.getString(R.string.already_in_playlist) + " " + destination.playlist.name
                TopToaster.show(message, iconRes = R.drawable.playlist_add)
                finish()
            }
        }
        return
    }

    val single = songs.singleOrNull()
    if (single != null) {
        SongMenu(
            originalSong = single,
            navController = navController,
            onDismiss = onDismiss,
            onAddToPlaylist = { copying = true },
            collectionOptions = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SheetOptionRow(title = remove, leading = { SheetIcon(R.drawable.delete) }, enabled = !busy, onClick = { confirming = true })
                    SheetOptionRow(title = stringResource(R.string.create_playlist), leading = { SheetIcon(R.drawable.podium_add) }, enabled = !busy, onClick = { creating = true })
                }
            },
        )
    } else {
        Text(count, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SheetOptionRow(title = remove, leading = { SheetIcon(R.drawable.delete) }, enabled = !busy, onClick = { confirming = true })
            SheetOptionRow(title = stringResource(R.string.add_to_playlist), leading = { SheetIcon(R.drawable.playlist_add) }, enabled = !busy, onClick = { copying = true })
            SheetOptionRow(title = stringResource(R.string.create_playlist), leading = { SheetIcon(R.drawable.podium_add) }, enabled = !busy, onClick = { creating = true })
            SheetOptionRow(title = stringResource(R.string.pc_mode_stop), leading = { SheetIcon(R.drawable.podium_close) }, enabled = !busy, onClick = ::finish)
        }
    }

    if (confirming) {
        DefaultDialog(
            onDismiss = { confirming = false },
            content = { Text("$remove · $count", modifier = Modifier.padding(horizontal = 18.dp)) },
            buttons = {
                TextButton(onClick = { confirming = false }) { Text(stringResource(android.R.string.cancel)) }
                TextButton(onClick = {
                    confirming = false
                    runOperation {
                        val removed = if (playlistId == null) operations.removeLikes(ids) else operations.removeFromPlaylist(playlistId, entries)
                        if (removed > 0) finish()
                    }
                }) { Text(remove) }
            },
        )
    }
    if (creating) {
        CreatePlaylistDialog(
            onDismiss = { creating = false },
            allowSyncing = false,
            initialSongIds = ids,
            topSongId = ids.firstOrNull(),
            topSongArtworkUrl = songs.firstOrNull()?.song?.thumbnailUrl,
            onPlaylistCreated = { finish() },
        )
    }
}
