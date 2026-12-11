package app.podium.feature.library

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.podium.core.designsystem.component.FocusList
import app.podium.core.designsystem.component.ListInputEffect
import app.podium.core.designsystem.component.LocalOverlayHost
import app.podium.core.designsystem.component.LocalScreenInsets
import app.podium.core.designsystem.component.MenuAction
import app.podium.core.designsystem.component.MenuRow
import app.podium.core.designsystem.component.MenuSpec
import app.podium.core.designsystem.component.TrackRow
import app.podium.core.designsystem.symbol.PodiumSymbol
import app.podium.core.interaction.rememberFocusListState
import app.podium.core.model.Track
import app.podium.core.model.TrackId
import app.podium.opus.opusId
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.db.CollectionSelection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private const val ActionsRow = 0
private const val CloseRow = 1
private const val FirstSongRow = 2

/** The naming screen can return these entry keys to the same collection on cancel. */
internal data class VintageSelectionResume(val entryIds: Set<String>, val query: String? = null)

@Composable
internal fun <T : Any> VintageCollectionSelection(
    collectionTitle: String,
    playlistId: String?,
    entries: List<T>,
    keyOf: (T) -> String,
    songOf: (T) -> Track,
    playlists: PlaylistRepository,
    operations: CollectionSelection,
    onRemove: suspend (List<T>) -> Int,
    onIndividual: (T, List<MenuAction>) -> Unit,
    checked: Set<String>,
    onCheckedChange: (Set<String>) -> Unit,
    onCreate: (List<TrackId>, Set<String>) -> Unit,
    onClose: () -> Unit,
) {
    val selected = entries.filter { keyOf(it) in checked }
    val overlay = LocalOverlayHost.current
    val focus = rememberFocusListState("selected:$playlistId")
    val scope = rememberCoroutineScope()
    val available by playlists.playlists.collectAsStateWithLifecycle()
    val destinations = available.orEmpty().filter { it.editable && it.id != playlistId }
    val pickedTitle = stringResource(R.string.pc_mode_n_selected, selected.size)
    val remove = stringResource(if (playlistId == null) R.string.action_remove_like else R.string.remove_from_playlist)
    val accept = stringResource(android.R.string.ok)
    val cancel = stringResource(android.R.string.cancel)
    val copy = stringResource(R.string.add_to_playlist)
    val create = stringResource(R.string.create_playlist)
    val error = stringResource(R.string.error_title)
    val already = stringResource(R.string.already_in_playlist)
    var working by remember { mutableStateOf(false) }

    fun runOperation(result: suspend () -> Boolean) {
        if (working) return
        working = true
        scope.launch {
            try {
                if (result()) onClose()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                overlay.show(MenuSpec(error, listOf(MenuAction(accept, localizeLabel = false) {}), localizeTitle = false))
            } finally {
                working = false
            }
        }
    }

    fun showActions() {
        if (selected.isEmpty() || working) return
        val tracks = selected.map { songOf(it).id }
        val actions = buildList {
            add(MenuAction(remove, localizeLabel = false) {
                overlay.show(MenuSpec("$collectionTitle · $pickedTitle", listOf(
                    MenuAction(remove, localizeLabel = false) { runOperation { onRemove(selected) > 0 } },
                    MenuAction(cancel, localizeLabel = false) {},
                ), localizeTitle = false))
            })
            add(MenuAction(copy, enabled = destinations.isNotEmpty(), localizeLabel = false) {
                overlay.show(MenuSpec(copy, destinations.map { playlist ->
                    MenuAction(playlist.name, localizeLabel = false, artworkUri = playlist.artworkUris.firstOrNull()) {
                        runOperation {
                            val added = operations.copyTo(playlist.id, tracks.map { it.opusId })
                            if (added == 0) overlay.show(MenuSpec(
                                "$already ${playlist.name}", listOf(MenuAction(accept, localizeLabel = false) {}), localizeTitle = false,
                            ))
                            added > 0
                        }
                    }
                }, localizeTitle = false))
            })
            add(MenuAction(create, localizeLabel = false) {
                onCreate(tracks, selected.mapTo(HashSet(), keyOf))
                onClose()
            })
        }
        val single = selected.singleOrNull()
        if (single != null) onIndividual(single, actions)
        else overlay.show(MenuSpec(pickedTitle, actions, localizeTitle = false))
    }

    fun activate(index: Int) {
        when (index) {
            ActionsRow -> showActions()
            CloseRow -> onClose()
            else -> entries.getOrNull(index - FirstSongRow)?.let {
                val id = keyOf(it)
                onCheckedChange(if (id in checked) checked - id else checked + id)
            }
        }
    }
    ListInputEffect(focus, onActivate = ::activate)
    FocusList(
        items = (0 until entries.size + FirstSongRow).toList(), state = focus,
        key = { row ->
            when (row) {
                ActionsRow -> "selection-actions"
                CloseRow -> "selection-close"
                else -> "song:${keyOf(entries[row - FirstSongRow])}"
            }
        },
        contentPadding = LocalScreenInsets.current.listPadding(),
        onActivate = ::activate,
        focusable = { it != ActionsRow || (selected.isNotEmpty() && !working) },
        modifier = Modifier.fillMaxSize(),
    ) { row, _, focused ->
        when (row) {
            ActionsRow -> MenuRow(
                stringResource(R.string.pc_mode_actions), focused, value = pickedTitle,
                leading = PodiumSymbol.More, enabled = selected.isNotEmpty() && !working,
                localizeLabel = false, localizeValue = false,
            )
            CloseRow -> MenuRow(stringResource(R.string.pc_mode_stop), focused, localizeLabel = false, showChevron = false)
            else -> {
                val entry = entries[row - FirstSongRow]
                val track = songOf(entry)
                val marked = keyOf(entry) in checked
                TrackRow(
                    track.title, track.artistDisplay, focused, track.artwork?.uri,
                    modifier = Modifier.semantics { toggleableState = if (marked) ToggleableState.On else ToggleableState.Off },
                    trailing = if (marked) "✓" else "○",
                )
            }
        }
    }
}
