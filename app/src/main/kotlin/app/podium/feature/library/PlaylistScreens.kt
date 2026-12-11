package app.podium.feature.library

import app.podium.core.designsystem.i18n.uiText

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.podium.core.designsystem.component.DetailHeader
import app.podium.core.designsystem.component.FocusList
import app.podium.core.designsystem.component.ListInputEffect
import app.podium.core.designsystem.component.LoadingScreen
import app.podium.core.designsystem.component.LocalModernInterface
import app.podium.core.designsystem.component.LocalOverlayHost
import app.podium.core.designsystem.component.LocalScreenInsets
import app.podium.core.designsystem.component.MenuAction
import app.podium.core.designsystem.component.MenuPreview
import app.podium.core.designsystem.component.MenuRow
import app.podium.core.designsystem.component.MenuSpec
import app.podium.core.designsystem.component.PlaylistEditor
import app.podium.core.designsystem.component.SectionHeader
import app.podium.core.designsystem.component.TrackRow
import app.podium.core.designsystem.component.formatDuration
import app.podium.core.designsystem.symbol.PodiumSymbol
import app.podium.core.interaction.InputTargetEffect
import app.podium.core.interaction.PodiumInput
import app.podium.core.interaction.WheelButton
import app.podium.core.interaction.WheelContext
import app.podium.core.interaction.rememberFocusListState
import app.podium.core.interaction.rememberPodiumHaptics
import app.podium.player.api.CollectionControls
import app.podium.core.model.Availability
import app.podium.core.model.Track
import app.podium.core.model.TrackId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private sealed interface PlaylistsRow {
    val key: String

    data object New : PlaylistsRow { override val key = PlaylistKeys.NEW }

    /** Where the playlists will be, while there are none (not focusable). */
    data object Hint : PlaylistsRow { override val key = "hint" }

    data class One(val playlist: LibraryPlaylist) : PlaylistsRow { override val key = playlist.id }
}

/** Music ▸ Playlists (D-106): New playlist, then the listener's playlists, the latest changed first. */
@Composable
fun PlaylistsScreen(repository: PlaylistRepository, onOpen: (LibraryPlaylist) -> Unit, onNew: () -> Unit) {
    val playlists by repository.playlists.collectAsStateWithLifecycle()
    val rows = remember(playlists) {
        buildList {
            add(PlaylistsRow.New)
            playlists.orEmpty().forEach { add(PlaylistsRow.One(it)) }
            if (playlists?.isEmpty() == true) add(PlaylistsRow.Hint)
        }
    }
    val focus = rememberFocusListState("playlists")
    val activate: (Int) -> Unit = { i ->
        when (val row = rows.getOrNull(i)) {
            PlaylistsRow.New -> {
                PendingPlaylistSongs.songs = emptyList()
                onNew()
            }
            is PlaylistsRow.One -> onOpen(row.playlist)
            PlaylistsRow.Hint, null -> Unit
        }
    }
    ListInputEffect(focus, onActivate = activate)
    if (playlists == null) {
        LoadingScreen()
        return
    }
    FocusList(
        items = rows,
        state = focus,
        key = { it.key },
        contentPadding = LocalScreenInsets.current.listPadding(),
        onActivate = activate,
        focusable = { it !is PlaylistsRow.Hint },
        preview = { row -> (row as? PlaylistsRow.One)?.playlist?.artworkUris?.takeIf { it.isNotEmpty() }?.let { MenuPreview.Artwork(it) } ?: MenuPreview.None },
        modifier = Modifier.fillMaxSize(),
    ) { row, _, focused ->
        when (row) {
            PlaylistsRow.New -> MenuRow("New playlist", focused, leading = PodiumSymbol.PlaylistPlay)
            is PlaylistsRow.One -> TrackRow(
                row.playlist.name,
                if (row.playlist.trackCount == 0) "No songs yet" else songCount(row.playlist.trackCount),
                focused,
                row.playlist.artworkUris.firstOrNull(),
            )
            PlaylistsRow.Hint -> SectionHeader(uiText("Make one here, or hold Center on any song and choose Add to playlist."))
        }
    }
}

private sealed interface PlaylistRow {
    val key: String

    data object Header : PlaylistRow { override val key = "header" }
    data object Play : PlaylistRow { override val key = "play" }
    data object Shuffle : PlaylistRow { override val key = "shuffle" }
    data object Select : PlaylistRow { override val key = "select" }
    data object AddSongs : PlaylistRow { override val key = PlaylistKeys.ADD_SONGS }
    data object Rename : PlaylistRow { override val key = PlaylistKeys.RENAME }
    data object Delete : PlaylistRow { override val key = "delete" }

    data class Song(val entry: LibraryPlaylistEntry, val index: Int) : PlaylistRow { override val key = "entry:${entry.entryId}" }
}

/** The rows the playlist screens' next columns go back to (a miniature rests on them). */
object PlaylistKeys {
    const val NEW = "new"
    const val ADD_SONGS = "add-songs"
    const val RENAME = "rename"
}

/**
 * One playlist (D-106): Play, Shuffle, Add songs, Rename and Delete, then its songs. Center plays from
 * a song; holding Center offers Move (the Wheel carries the song, Center sets it down, Menu puts it
 * back), Remove from playlist, Play next, Add to Up Next and Add to playlist.
 */
@Composable
internal fun PlaylistScreen(
    repository: PlaylistRepository,
    playlistId: String,
    name: String,
    onPlay: PlayTracks,
    onShuffle: (tracks: List<Track>, label: String) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onAddSongs: () -> Unit,
    onRename: (currentName: String) -> Unit,
    onDeleted: () -> Unit,
    selectionOperations: com.mochyy.mochymusic.db.CollectionSelection,
    onCreateWithSelection: (List<TrackId>, VintageSelectionResume) -> Unit,
    restoredSelection: VintageSelectionResume?,
    onSelectionRestored: () -> Unit,
    controls: CollectionControls? = null,
) {
    val loaded = rememberLoaded(repository, playlistId) { repository.playlist(playlistId) }
    val detail = loaded?.value
    val title = detail?.playlist?.name ?: name
    val editable = detail?.playlist?.editable == true
    val stored = detail?.entries.orEmpty()
    // What the list shows: the stored order, or a move just made until the stored order catches up.
    var placed by remember(stored) { mutableStateOf(stored) }
    val latest by rememberUpdatedState(placed)
    val overlay = LocalOverlayHost.current
    val picker = LocalPlaylistPicker.current
    val haptics = rememberPodiumHaptics()

    // Wheel move mode, as in Up Next: the song lifts, turning carries it, Center sets it down.
    var moving by remember { mutableStateOf<Long?>(null) }
    var moveTo by remember { mutableIntStateOf(0) }
    var selecting by remember(playlistId) { mutableStateOf(false) }
    var marked by remember(playlistId) { mutableStateOf(emptySet<String>()) }
    LaunchedEffect(restoredSelection, editable) {
        if (restoredSelection != null && editable) {
            marked = restoredSelection.entryIds
            selecting = true
            onSelectionRestored()
        }
    }
    val entries = moving?.let { placed.moved(it, moveTo) } ?: placed
    val tracks = entries.map { it.track }
    val playable = tracks.filter { it.availability !is Availability.Unavailable }
    val covers = detail?.playlist?.artworkUris.orEmpty()

    val rows = buildList {
        add(PlaylistRow.Header)
        if (playable.isNotEmpty()) {
            add(PlaylistRow.Play)
            add(PlaylistRow.Shuffle)
        }
        if (editable) {
            if (entries.isNotEmpty()) add(PlaylistRow.Select)
            add(PlaylistRow.AddSongs)
            add(PlaylistRow.Rename)
            add(PlaylistRow.Delete)
        }
        entries.forEachIndexed { i, e -> add(PlaylistRow.Song(e, i)) }
    }
    val place: (Long, Int) -> Unit = { entryId, to ->
        val from = latest.indexOfFirst { it.entryId == entryId }
        val target = to.coerceIn(0, latest.lastIndex)
        if (from >= 0 && target != from) {
            placed = latest.moved(entryId, target)
            repository.move(playlistId, entryId, target)
        }
    }

    val focus = rememberFocusListState("playlist:$playlistId")
    val activate: (Int) -> Unit = { i ->
        when (val row = rows.getOrNull(i)) {
            PlaylistRow.Play -> controls?.playOrPause?.invoke(playable, title) ?: onPlay(playable, 0, title)
            PlaylistRow.Shuffle -> controls?.toggleShuffle?.invoke() ?: onShuffle(playable, title)
            PlaylistRow.Select -> selecting = true
            PlaylistRow.AddSongs -> onAddSongs()
            PlaylistRow.Rename -> onRename(title)
            PlaylistRow.Delete -> overlay.show(
                MenuSpec(
                    "Delete “$title”?",
                    listOf(
                        MenuAction("Delete playlist") {
                            repository.delete(playlistId)
                            onDeleted()
                        },
                        MenuAction("Keep it") {},
                    ),
                ),
            )
            is PlaylistRow.Song -> if (row.entry.track.availability !is Availability.Unavailable) {
                val index = tracks.take(row.index).count { it.availability !is Availability.Unavailable }
                controls?.selectTrack?.invoke(playable, index, title) ?: onPlay(playable, index, title)
            }
            PlaylistRow.Header, null -> Unit
        }
    }
    fun showSongOptions(row: PlaylistRow.Song, selectionActions: List<MenuAction>? = null) {
        val track = row.entry.track
        overlay.show(
            MenuSpec(
                track.title,
                buildList {
                    if (editable) {
                        add(MenuAction("Move", enabled = entries.size > 1) {
                            haptics.dragStart()
                            selecting = false
                            marked = emptySet()
                            moving = row.entry.entryId
                            moveTo = row.index
                        })
                        if (selectionActions == null) add(
                            MenuAction("Remove from playlist") {
                                placed = latest.filterNot { it.entryId == row.entry.entryId }
                                repository.remove(playlistId, row.entry.entryId)
                            },
                        )
                    }
                    add(MenuAction("Play next") { onPlayNext(track) })
                    add(MenuAction("Add to Up Next") { onAddToQueue(track) })
                    if (selectionActions != null) addAll(selectionActions)
                    else if (picker != null) add(MenuAction("Add to playlist") { picker.show(overlay, listOf(track.id)) })
                },
                localizeTitle = false,
            ),
        )
    }
    val longPress: (Int) -> Unit = { i -> (rows.getOrNull(i) as? PlaylistRow.Song)?.let { showSongOptions(it) } }
    if (selecting && editable) {
        VintageCollectionSelection(
            collectionTitle = title, playlistId = playlistId, entries = stored,
            keyOf = { it.entryId.toString() }, songOf = { it.track },
            playlists = repository, operations = selectionOperations,
            onRemove = { chosen -> selectionOperations.removeFromPlaylist(playlistId, chosen.mapTo(HashSet()) { it.entryId }) },
            onIndividual = { entry, actions ->
                val index = entries.indexOfFirst { it.entryId == entry.entryId }
                if (index >= 0) showSongOptions(PlaylistRow.Song(entry, index), actions)
            },
            checked = marked,
            onCheckedChange = { marked = it },
            onCreate = { tracks, entries -> onCreateWithSelection(tracks, VintageSelectionResume(entries)) },
            onClose = {
                selecting = false
                marked = emptySet()
            },
        )
        return
    }
    ListInputEffect(focus, onActivate = activate, onLongPress = longPress)

    moving?.let { entryId ->
        // Registered after the list, so it's on top while a song is being moved.
        InputTargetEffect(WheelContext.QUEUE) { input ->
            when (input) {
                is PodiumInput.Rotate -> {
                    val next = (moveTo + input.detents).coerceIn(0, latest.lastIndex)
                    // Past each song a slot's tick; at the ends, the stop.
                    if (next == moveTo) haptics.boundary() else haptics.dragStep()
                    moveTo = next
                    true
                }
                is PodiumInput.Press -> when (input.button) {
                    WheelButton.CENTER -> {
                        place(entryId, moveTo)
                        haptics.drop()
                        moving = null
                        true
                    }
                    WheelButton.MENU -> {
                        // Put back where it was.
                        haptics.reject()
                        moving = null
                        true
                    }
                    else -> false
                }
                else -> true
            }
        }
        // Keep the lifted song under the lens as it travels.
        val row = rows.indexOfFirst { it is PlaylistRow.Song && it.entry.entryId == entryId }
        LaunchedEffect(row) { if (row >= 0) focus.focus(row) }
    }

    if (loaded == null) {
        LoadingScreen()
        return
    }
    if (detail == null) {
        EmptyState(PodiumSymbol.PlaylistPlay, "This playlist isn't here anymore", "It may have been deleted. Go back to Playlists.")
        return
    }
    FocusList(
        items = rows,
        state = focus,
        key = { it.key },
        contentPadding = LocalScreenInsets.current.listPadding(),
        onActivate = activate,
        onLongPress = longPress,
        focusable = { it !is PlaylistRow.Header },
        preview = { row ->
            when (row) {
                is PlaylistRow.Song -> MenuPreview.Artwork(listOfNotNull(row.entry.track.artwork?.uri))
                else -> if (covers.isEmpty()) MenuPreview.None else MenuPreview.Artwork(covers)
            }
        },
        modifier = Modifier.fillMaxSize(),
    ) { row, _, focused ->
        when (row) {
            PlaylistRow.Header -> DetailHeader(
                covers.firstOrNull(),
                title,
                if (entries.isEmpty()) "No songs yet" else songCount(entries.size),
                listOfNotNull(playlistLength(tracks)),
            )
            PlaylistRow.Play -> {
                val playing = controls?.playing == true
                MenuRow(if (playing) "Pause" else "Play", focused,
                    leading = if (playing) PodiumSymbol.Pause else PodiumSymbol.Play, showChevron = false)
            }
            PlaylistRow.Shuffle -> MenuRow("Shuffle", focused, leading = PodiumSymbol.Shuffle, showChevron = false,
                value = controls?.let { if (it.shuffled) "On" else "Off" })
            PlaylistRow.Select -> MenuRow(
                androidx.compose.ui.res.stringResource(com.mochyy.mochymusic.R.string.pc_mode_select),
                focused, localizeLabel = false,
            )
            PlaylistRow.AddSongs -> MenuRow("Add songs", focused)
            PlaylistRow.Rename -> MenuRow("Rename", focused)
            PlaylistRow.Delete -> MenuRow("Delete playlist", focused, showChevron = false)
            is PlaylistRow.Song -> TrackRow(
                title = row.entry.track.title,
                subtitle = row.entry.track.artistDisplay,
                focused = focused,
                artworkUri = row.entry.track.artwork?.uri,
                trailing = formatDuration(row.entry.track.durationMs),
                note = if (row.entry.entryId == moving) "Turn to move, press to place" else null,
            )
        }
    }
}

/** The entries with [entryId] moved so it ends up at [to]. */
internal fun List<LibraryPlaylistEntry>.moved(entryId: Long, to: Int): List<LibraryPlaylistEntry> {
    val from = indexOfFirst { it.entryId == entryId }
    if (from < 0 || to !in indices || to == from) return this
    val list = toMutableList()
    list.add(to, list.removeAt(from))
    return list
}

/**
 * A playlist ▸ Add songs (D-106): every song, A to Z. Center adds the focused song, and on a song
 * that's in the playlist takes its latest addition back out.
 */
@Composable
fun AddSongsScreen(library: LibraryRepository, repository: PlaylistRepository, playlistId: String) {
    val (tracks, loading) = rememberTracks(library)
    val detail = rememberLoaded(repository, playlistId) { repository.playlist(playlistId) }?.value
    // Each song in the playlist, with its entries (the latest last).
    val inPlaylist = remember(detail) { detail?.entries.orEmpty().groupBy({ it.track.id }, { it.entryId }) }
    val haptics = rememberPodiumHaptics()
    val focus = rememberFocusListState("add-songs:$playlistId")
    val toggle: (Int) -> Unit = { i ->
        tracks.getOrNull(i)?.let { track ->
            val entries = inPlaylist[track.id]
            if (entries.isNullOrEmpty()) {
                repository.add(playlistId, listOf(track.id))
                haptics.toggle(on = true)
            } else {
                repository.remove(playlistId, entries.max())
                haptics.toggle(on = false)
            }
        }
    }
    ListInputEffect(focus, onActivate = toggle)
    when {
        loading -> LoadingScreen("Reading your music")
        tracks.isEmpty() -> EmptyState(PodiumSymbol.Note, "No songs yet", noMusic(library))
        else -> FocusList(
            items = tracks,
            state = focus,
            key = { it.id.value },
            contentPadding = LocalScreenInsets.current.listPadding(),
            onActivate = toggle,
            preview = { MenuPreview.Artwork(listOfNotNull(it.artwork?.uri)) },
            modifier = Modifier.fillMaxSize(),
        ) { track, _, focused ->
            TrackRow(
                title = track.title,
                subtitle = track.artistDisplay,
                focused = focused,
                artworkUri = track.artwork?.uri,
                trailing = formatDuration(track.durationMs),
                note = if (track.id in inPlaylist) "Added" else null,
            )
        }
    }
}

/**
 * Naming a new playlist, with any songs waiting for it, or renaming one (D-106). Center on the last
 * row saves, as does the keyboard's Done.
 */
@Composable
fun NamePlaylistScreen(
    repository: PlaylistRepository,
    playlistId: String?,
    currentName: String,
    onRenamed: () -> Unit,
    /** A new playlist [id] named [name]; [withSongs] when songs were waiting for it. */
    onCreated: (id: String, name: String, withSongs: Boolean) -> Unit,
    songsToCreate: List<TrackId>? = null,
    createSelection: Boolean = false,
) {
    val playlists by repository.playlists.collectAsStateWithLifecycle()
    val currentCover = playlists?.firstOrNull { it.id == playlistId }?.coverKey
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val haptics = rememberPodiumHaptics()
    var failed by remember { mutableStateOf(false) }
    val modern = LocalModernInterface.current
    val pending = rememberSaveable(playlistId) {
        if (modern && playlistId == null) PendingPlaylistSongs.songs.map { it.value }.also { PendingPlaylistSongs.songs = emptyList() }
        else emptyList()
    }
    PlaylistEditor(currentName, currentCover, editing = playlistId != null, canEditCover = true, saving = saving, saveFailed = failed) { name, coverKey ->
        if (saving) return@PlaylistEditor
        saving = true
        if (playlistId != null) {
            repository.rename(playlistId, name, coverKey)
            haptics.confirm()
            onRenamed()
        } else {
            scope.launch {
                failed = false
                try {
                    val songs = songsToCreate ?: if (modern) pending.map(::TrackId) else PendingPlaylistSongs.songs
                    val id = if (createSelection) repository.createSelection(name, songs, coverKey)
                        else repository.create(name, songs, coverKey)
                    if (!modern && songsToCreate == null) PendingPlaylistSongs.songs = emptyList()
                    haptics.confirm()
                    onCreated(id, name, songs.isNotEmpty())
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
