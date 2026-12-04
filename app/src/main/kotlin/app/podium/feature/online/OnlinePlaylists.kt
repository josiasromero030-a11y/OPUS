package app.podium.feature.online

import app.podium.player.api.CollectionControls
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.podium.core.designsystem.component.DetailHeader
import app.podium.core.designsystem.component.FocusList
import app.podium.core.designsystem.component.ListInputEffect
import app.podium.core.designsystem.component.LocalModernInterface
import app.podium.core.designsystem.component.LocalScreenInsets
import app.podium.core.designsystem.component.MenuAction
import app.podium.core.designsystem.component.MenuPreview
import app.podium.core.designsystem.component.MenuRow
import app.podium.core.designsystem.component.MenuSpec
import app.podium.core.designsystem.component.PlaylistEditor
import app.podium.core.designsystem.symbol.PodiumSymbol
import app.podium.core.interaction.rememberFocusListState
import app.podium.core.model.Availability
import app.podium.core.model.Track
import app.podium.core.model.TrackId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * ONLINE ▸ Playlists (D-34): the listener's online playlists, separate from anything local. Until a
 * source can hold them they live on the device; every one belongs to its online source.
 */
@Composable
fun OnlinePlaylistsScreen(repository: OnlineRepository, navigate: (OnlinePlace) -> Unit, onImport: (() -> Unit)? = null) {
    val playlists by repository.playlists.collectAsStateWithLifecycle(initialValue = null)
    val list = playlists ?: return
    val entries = listOf(
        OnlineEntry("New playlist", MenuPreview.None, leading = PodiumSymbol.PlaylistPlay, chevron = true) {
            PendingPlaylist.tracks = emptyList()
            navigate(OnlinePlace.NamePlaylist())
        },
    ) + listOfNotNull(onImport?.let {
        OnlineEntry("Import playlist", MenuPreview.None, leading = PodiumSymbol.PlaylistPlay, chevron = true) { it() }
    }) + list.map { p ->
        OnlineEntry(p.name, p.artworkUri?.let { MenuPreview.Artwork(listOf(it)) } ?: MenuPreview.None, value = if (p.trackCount == 1) "1 song" else "${p.trackCount} songs", key = "playlist:${p.id}", localizeLabel = false, artworkUri = p.artworkUri) {
            navigate(OnlinePlace.MyPlaylist(p.id, p.name))
        }
    }
    OnlinePaperMenu(entries, "online-playlists")
}

private sealed interface MineRow {
    data object Header : MineRow
    data class Pending(val value: PendingOnlineTrack) : MineRow
    data object Play : MineRow
    data object Shuffle : MineRow
    data object Rename : MineRow
    data object Delete : MineRow
    data class Entry(val entry: OnlinePlaylistEntry, val index: Int) : MineRow
}

/** One online playlist: Play, Shuffle, Rename, Delete, then its songs (hold Center to move or remove one). */
@Composable
fun OnlineMyPlaylistScreen(place: OnlinePlace.MyPlaylist, repository: OnlineRepository, actions: OnlineActions, navigate: (OnlinePlace) -> Unit, controls: CollectionControls? = null) {
    val contents by remember(place.id) { repository.playlist(place.id) }.collectAsStateWithLifecycle(initialValue = null)
    val overlayHost = overlay()
    val scope = rememberCoroutineScope()
    val c = contents
    val entries = c?.entries.orEmpty()
    val playable = entries.map { it.track }.filter { it.availability !is Availability.Unavailable }
    val rows = remember(c) {
        if (c == null) emptyList()
        else buildList {
            add(MineRow.Header)
            if (playable.isNotEmpty()) {
                add(MineRow.Play)
                add(MineRow.Shuffle)
            }
            add(MineRow.Rename)
            add(MineRow.Delete)
            val ordered = entries.mapIndexed { i, e -> (e.position ?: i.toDouble() + 1) to MineRow.Entry(e, i) }
            val unfinished = c.pending.map { it.position.toDouble() to MineRow.Pending(it) }
            (ordered + unfinished).sortedBy { it.first }.forEach { add(it.second) }
        }
    }
    val focus = rememberFocusListState("online-mine:${place.id}")
    val name = c?.playlist?.name ?: place.name
    val activate: (Int) -> Unit = { i ->
        when (val row = rows.getOrNull(i)) {
            MineRow.Play -> controls?.playOrPause?.invoke(playable, name) ?: actions.play(playable, 0, name)
            MineRow.Shuffle -> controls?.toggleShuffle?.invoke() ?: actions.shuffle(playable, name)
            MineRow.Rename -> navigate(OnlinePlace.NamePlaylist(place.id, name))
            MineRow.Delete -> overlayHost.show(
                MenuSpec("Delete “$name”?", listOf(MenuAction("Delete playlist") { repository.deletePlaylist(place.id) }, MenuAction("Keep it") {})),
            )
            is MineRow.Entry -> if (row.entry.track.availability !is Availability.Unavailable) {
                val index = entries.take(row.index).count { it.track.availability !is Availability.Unavailable }
                controls?.selectTrack?.invoke(playable, index, name) ?: actions.play(playable, index, name)
            }
            else -> Unit
        }
    }
    val longPress: (Int) -> Unit = { i ->
        (rows.getOrNull(i) as? MineRow.Entry)?.let { row ->
            val track = row.entry.track
            overlayHost.show(
                MenuSpec(
                    track.title,
                    buildList {
                        if (row.index > 0) add(MenuAction("Move up") { repository.movePlaylistEntry(place.id, row.entry.entryId, row.index - 1) })
                        if (row.index < entries.lastIndex) add(MenuAction("Move down") { repository.movePlaylistEntry(place.id, row.entry.entryId, row.index + 1) })
                        add(MenuAction("Remove from playlist") { repository.removeFromPlaylist(place.id, row.entry.entryId) })
                        add(MenuAction("More…") { showTrackMenu(overlayHost, track, repository, actions, scope, navigate) })
                    },
                 localizeTitle = false),
            )
        }
    }
    ListInputEffect(focus, onActivate = activate, onLongPress = longPress)
    if (c == null) return
    FocusList(
        items = rows,
        state = focus,
        key = {
            when (it) {
                MineRow.Header -> "header"
                is MineRow.Pending -> "pending:${it.value.position}"
                MineRow.Play -> "play"
                MineRow.Shuffle -> "shuffle"
                MineRow.Rename -> "rename"
                MineRow.Delete -> "delete"
                is MineRow.Entry -> "entry:${it.entry.entryId}"
            }
        },
        contentPadding = LocalScreenInsets.current.listPadding(),
        onActivate = activate,
        onLongPress = longPress,
        focusable = { it !is MineRow.Header },
        preview = { row ->
            when (row) {
                is MineRow.Entry -> MenuPreview.Artwork(listOfNotNull(row.entry.track.artwork?.uri))
                else -> c.playlist.artworkUri?.let { MenuPreview.Artwork(listOf(it)) }
                    ?: MenuPreview.Carousel(covers(entries.map { it.track }, 10))
            }
        },
        modifier = Modifier.fillMaxSize(),
    ) { row, _, focused ->
        when (row) {
            MineRow.Header -> DetailHeader(
                c.playlist.artworkUri ?: entries.firstNotNullOfOrNull { it.track.artwork?.uri },
                name,
                if (entries.size == 1) "1 song" else "${entries.size} songs",
                listOfNotNull(c.playlist.description ?: "Online playlist on this device",
                    "Partial import".takeIf { c.playlist.importIncomplete == true }),
            )
            is MineRow.Pending -> MenuRow(
                "${row.value.position}. ${row.value.title ?: app.podium.core.designsystem.i18n.uiText("Unknown track")}",
                focused, value = listOfNotNull(row.value.artists?.takeIf(String::isNotBlank),
                    app.podium.core.designsystem.i18n.uiText("Pending review")).joinToString(" · "),
                showChevron = false, localizeLabel = false, wrapText = true,
            )
            MineRow.Play -> {
                val playing = controls?.playing == true
                MenuRow(if (playing) "Pause" else "Play", focused,
                    leading = if (playing) PodiumSymbol.Pause else PodiumSymbol.Play, showChevron = false)
            }
            MineRow.Shuffle -> MenuRow("Shuffle", focused, leading = PodiumSymbol.Shuffle, showChevron = false,
                value = controls?.let { if (it.shuffled) "On" else "Off" })
            MineRow.Rename -> MenuRow("Rename", focused, showChevron = true)
            MineRow.Delete -> MenuRow("Delete playlist", focused, showChevron = false)
            is MineRow.Entry -> OnlineTrackRow(row.entry.track, focused)
        }
    }
}

val LocalPlaylistTrackLookup = staticCompositionLocalOf<(suspend (TrackId) -> Track?)?> { null }

/** Naming a new playlist (with any songs waiting for it) or renaming one; Center on Done saves. */
@Composable
fun OnlineNamePlaylistScreen(place: OnlinePlace.NamePlaylist, repository: OnlineRepository, back: () -> Unit) {
    val id = place.playlistId
    val playlist = if (id == null) null else {
        remember(repository, id) { repository.playlist(id) }.collectAsStateWithLifecycle(initialValue = null).value?.playlist
    }
    var saving by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val modern = LocalModernInterface.current
    val initialTracks = remember(id) { if (modern && id == null) PendingPlaylist.tracks else emptyList() }
    val pending = rememberSaveable(id) {
        initialTracks.map { it.id.value }.also { if (modern && id == null) PendingPlaylist.tracks = emptyList() }
    }
    val lookup = LocalPlaylistTrackLookup.current
    val scope = rememberCoroutineScope()
    PlaylistEditor(
        place.currentName, playlist?.coverKey, editing = id != null, canEditCover = id == null || playlist?.canEditCover == true,
        saving = saving, saveFailed = failed,
    ) { name, coverKey ->
        if (saving) return@PlaylistEditor
        saving = true
        if (id != null) {
            repository.renamePlaylist(id, name, coverKey)
            back()
        } else {
            scope.launch {
                failed = false
                try {
                    val tracks = when {
                        !modern -> PendingPlaylist.tracks
                        initialTracks.isNotEmpty() -> initialTracks
                        else -> pending.mapNotNull { lookup?.invoke(TrackId(it)) }
                    }
                    check(!modern || tracks.size == pending.size)
                    repository.createPlaylist(name, tracks, coverKey)
                    if (!modern) PendingPlaylist.tracks = emptyList()
                    back()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    failed = true
                    saving = false
                }
            }
        }
    }
}
