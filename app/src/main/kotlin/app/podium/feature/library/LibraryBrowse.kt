package app.podium.feature.library

import app.podium.core.designsystem.i18n.LocalAppLanguage
import app.podium.core.designsystem.i18n.uiText

import androidx.compose.runtime.derivedStateOf
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.podium.core.designsystem.artwork.ArtworkImage
import app.podium.core.designsystem.component.DetailHeader
import app.podium.core.designsystem.component.FocusList
import app.podium.core.designsystem.component.KeyboardAction
import app.podium.core.designsystem.component.KeyboardAwayOnLeave
import app.podium.core.designsystem.component.PaperTextField
import app.podium.core.designsystem.component.ListInputEffect
import app.podium.core.designsystem.component.LoadingScreen
import app.podium.core.designsystem.component.LocalMiniatureFocusKey
import app.podium.core.designsystem.component.LocalOverlayHost
import app.podium.core.designsystem.component.LocalRowPadding
import app.podium.core.designsystem.component.LocalScreenInsets
import app.podium.core.designsystem.component.MenuAction
import app.podium.core.designsystem.component.MenuPreview
import app.podium.core.designsystem.component.MenuRow
import app.podium.core.designsystem.component.MenuSpec
import app.podium.core.designsystem.component.MessageState
import app.podium.core.designsystem.component.TrackRow
import app.podium.core.designsystem.component.formatDuration
import app.podium.core.designsystem.component.illuminated
import app.podium.core.designsystem.symbol.PodiumSymbol
import app.podium.core.designsystem.theme.PodiumTheme
import app.podium.core.designsystem.theme.Spacing
import app.podium.core.designsystem.type.PodiumText
import app.podium.core.interaction.rememberFocusListState
import app.podium.player.api.CollectionControls
import app.podium.core.model.AlbumId
import app.podium.core.model.ArtistId
import app.podium.core.model.Track
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.db.matchesCollectionQuery
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Play [tracks] from [index], as a context labelled [label] ("Continuing from …"). */
typealias PlayTracks = (tracks: List<Track>, index: Int, label: String) -> Unit

@Composable
internal fun rememberTracks(repository: LibraryRepository): Pair<List<Track>, Boolean> {
    val state by repository.songs.collectAsStateWithLifecycle()
    return (state as? LibraryState.Ready)?.tracks.orEmpty() to (state is LibraryState.Loading)
}

/** A value from the library, once it has loaded (null while loading). */
internal class Loaded<T>(val value: T)

@Composable
internal fun <T> rememberLoaded(vararg keys: Any?, initial: Loaded<T>? = null, flow: () -> Flow<T>): Loaded<T>? {
    val loaded = remember(*keys) { flow().map { Loaded(it) } }
    return loaded.collectAsStateWithLifecycle(initialValue = initial).value
}

/**
 * Cover Flow's last order, so opening it again (or coming back from an album) shows the covers at
 * once while the library is read and ordered afresh off the main thread.
 */
private object CoverFlowMemo {
    @Volatile
    private var last: Pair<java.lang.ref.WeakReference<LibraryRepository>, List<LibraryAlbum>>? = null

    fun get(repository: LibraryRepository): List<LibraryAlbum>? = last?.takeIf { it.first.get() === repository }?.second

    fun put(repository: LibraryRepository, albums: List<LibraryAlbum>) {
        last = java.lang.ref.WeakReference(repository) to albums
    }
}

@Composable
internal fun EmptyState(symbol: PodiumSymbol, title: String, message: String) {
    val insets = LocalScreenInsets.current
    Box(Modifier.fillMaxSize().padding(top = insets.top, bottom = insets.bottom), contentAlignment = Alignment.Center) {
        MessageState(symbol, title, message)
    }
}

/**
 * Why a library list is empty, with the next step: music access is missing, or there's no music
 * in the folders Podium reads.
 */
internal fun noMusicMessage(accessMissing: Boolean): String =
    if (accessMissing) "Allow access to your music to see the songs on this phone."
    else "No music found on this phone. Add some songs, or pick other folders in Settings."

@Composable
internal fun noMusic(repository: LibraryRepository): String {
    val actions by repository.pendingActions.collectAsStateWithLifecycle()
    return noMusicMessage(actions.isNotEmpty())
}

/**
 * Long-press menu for a song, shared by every song list: Play next, Add to Up Next, Add to playlist
 * (D-106), then any [more] of the list's own.
 */
@Composable
internal fun songMenu(onPlayNext: (Track) -> Unit, onAddToQueue: (Track) -> Unit, more: List<MenuAction> = emptyList(),
    trackActions: (Track) -> List<MenuAction> = { emptyList() }): (Track) -> Unit {
    val show = nativeSongMenu(onPlayNext, onAddToQueue, more, trackActions, includePicker = true)
    return { track -> show(track, emptyList()) }
}

@Composable
private fun nativeSongMenu(onPlayNext: (Track) -> Unit, onAddToQueue: (Track) -> Unit, more: List<MenuAction> = emptyList(),
    trackActions: (Track) -> List<MenuAction> = { emptyList() }, includePicker: Boolean = true): (Track, List<MenuAction>) -> Unit {
    val overlay = LocalOverlayHost.current
    val picker = LocalPlaylistPicker.current
    return { track, extra ->
        overlay.show(
            MenuSpec(
                track.title,
                buildList {
                    add(MenuAction("Play next") { onPlayNext(track) })
                    add(MenuAction("Add to Up Next") { onAddToQueue(track) })
                    if (includePicker && picker != null) add(MenuAction("Add to playlist") { picker.show(overlay, listOf(track.id)) })
                    addAll(more)
                    addAll(trackActions(track))
                    addAll(extra)
                },
             localizeTitle = false),
        )
    }
}

/** Albums, A to Z. */
@Composable
fun AlbumsScreen(repository: LibraryRepository, onOpen: (AlbumId) -> Unit) {
    val loaded = rememberLoaded(repository) { repository.albums() }
    val albums = loaded?.value.orEmpty()
    val focus = rememberFocusListState("albums")
    ListInputEffect(focus, onActivate = { albums.getOrNull(it)?.let { a -> onOpen(a.id) } })
    when {
        loaded == null -> LoadingScreen()
        albums.isEmpty() -> EmptyState(PodiumSymbol.Album, "No albums yet", noMusic(repository))
        else -> FocusList(
            items = albums,
            state = focus,
            key = { it.id.value },
            contentPadding = LocalScreenInsets.current.listPadding(),
            onActivate = { onOpen(albums[it].id) },
            preview = { MenuPreview.Artwork(listOfNotNull(it.artworkUri)) },
            modifier = Modifier.fillMaxSize(),
        ) { album, _, focused ->
            TrackRow(album.title, album.artist, focused, album.artworkUri, trailing = album.year?.toString())
        }
    }
}

private sealed interface AlbumRow {
    data object Header : AlbumRow
    data class Song(val track: Track, val index: Int) : AlbumRow
}

/** One album: its cover and details, then its songs in disc and track order. */
@Composable
fun AlbumScreen(
    repository: LibraryRepository,
    albumId: AlbumId,
    onPlay: PlayTracks,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
) {
    val loaded = rememberLoaded(repository, albumId) { repository.album(albumId) }
    val detail = loaded?.value
    val album = detail?.album
    val songs = detail?.tracks.orEmpty()
    val focus = rememberFocusListState("album:${albumId.value}")
    val rows = remember(songs) { listOf(AlbumRow.Header) + songs.mapIndexed { i, t -> AlbumRow.Song(t, i) } }
    val overlay = LocalOverlayHost.current
    val picker = LocalPlaylistPicker.current
    val menu = songMenu(
        onPlayNext,
        onAddToQueue,
        more = if (picker != null && songs.size > 1) listOf(MenuAction("Add album to playlist") { picker.show(overlay, songs.map { it.id }) }) else emptyList(),
    )
    val activate: (Int) -> Unit = { i -> (rows.getOrNull(i) as? AlbumRow.Song)?.let { album?.let { a -> onPlay(songs, it.index, a.title) } } }
    ListInputEffect(focus, onActivate = activate, onLongPress = { i -> (rows.getOrNull(i) as? AlbumRow.Song)?.let { menu(it.track) } })
    when {
        loaded == null -> LoadingScreen()
        album == null -> EmptyState(PodiumSymbol.Album, "This album isn't here anymore", "Its songs may have been removed. Go back to Albums.")
        else -> FocusList(
            items = rows,
            state = focus,
            key = { if (it is AlbumRow.Song) it.track.id.value else "header" },
            contentPadding = LocalScreenInsets.current.listPadding(),
            onActivate = activate,
            onLongPress = { i -> (rows[i] as? AlbumRow.Song)?.let { menu(it.track) } },
            focusable = { it is AlbumRow.Song },
            preview = { MenuPreview.Artwork(listOfNotNull(album.artworkUri)) },
            modifier = Modifier.fillMaxSize(),
        ) { row, _, focused ->
            when (row) {
                AlbumRow.Header -> DetailHeader(album.artworkUri, album.title, album.artist, listOfNotNull(songCount(album.trackCount), album.year?.toString()))
                is AlbumRow.Song -> TrackRow(
                    title = row.track.title,
                    subtitle = row.track.artistDisplay,
                    focused = focused,
                    artworkUri = null,
                    trailing = formatDuration(row.track.durationMs),
                    number = row.track.trackNumber ?: (row.index + 1),
                )
            }
        }
    }
}

private fun albumCount(n: Int) = if (n == 1) "1 album" else "$n albums"

/** Artists, A to Z. */
@Composable
fun ArtistsScreen(repository: LibraryRepository, onOpen: (ArtistId) -> Unit) {
    val loaded = rememberLoaded(repository) { repository.artists() }
    val artists = loaded?.value.orEmpty()
    val focus = rememberFocusListState("artists")
    ListInputEffect(focus, onActivate = { artists.getOrNull(it)?.let { a -> onOpen(a.id) } })
    when {
        loaded == null -> LoadingScreen()
        artists.isEmpty() -> EmptyState(PodiumSymbol.Artist, "No artists yet", noMusic(repository))
        else -> FocusList(
            items = artists,
            state = focus,
            key = { it.id.value },
            contentPadding = LocalScreenInsets.current.listPadding(),
            onActivate = { onOpen(artists[it].id) },
            preview = { a -> a.artworkUri?.let { MenuPreview.Artwork(listOf(it), round = true) } ?: MenuPreview.Artwork(a.covers) },
            modifier = Modifier.fillMaxSize(),
        ) { artist, _, focused ->
            TrackRow(
                artist.name,
                albumCount(artist.albumCount),
                focused,
                artist.artworkUri,
                trailing = artist.trackCount.toString(),
                roundArtwork = true,
            )
        }
    }
}

private sealed interface ArtistRow {
    data object Header : ArtistRow
    data object AllSongs : ArtistRow
    data class AlbumEntry(val album: LibraryAlbum) : ArtistRow
}

/** One artist: all their songs, then their albums. */
@Composable
fun ArtistScreen(repository: LibraryRepository, artistId: ArtistId, onOpenAlbum: (AlbumId) -> Unit, onPlay: PlayTracks) {
    val loaded = rememberLoaded(repository, artistId) { repository.artist(artistId) }
    val detail = loaded?.value
    val artist = detail?.artist
    val rows = remember(detail) { listOf(ArtistRow.Header, ArtistRow.AllSongs) + detail?.albums.orEmpty().map { ArtistRow.AlbumEntry(it) } }
    val focus = rememberFocusListState("artist:${artistId.value}")
    val activate: (Int) -> Unit = { i ->
        when (val row = rows.getOrNull(i)) {
            ArtistRow.AllSongs -> detail?.let { onPlay(it.tracks, 0, it.artist.name) }
            is ArtistRow.AlbumEntry -> onOpenAlbum(row.album.id)
            ArtistRow.Header, null -> Unit
        }
    }
    ListInputEffect(focus, onActivate = activate)
    when {
        loaded == null -> LoadingScreen()
        artist == null -> EmptyState(PodiumSymbol.Artist, "This artist isn't here anymore", "Their songs may have been removed. Go back to Artists.")
        else -> FocusList(
            items = rows,
            state = focus,
            key = {
                when (it) {
                    ArtistRow.Header -> "header"
                    ArtistRow.AllSongs -> "all"
                    is ArtistRow.AlbumEntry -> it.album.id.value
                }
            },
            contentPadding = LocalScreenInsets.current.listPadding(),
            onActivate = activate,
            focusable = { it !is ArtistRow.Header },
            preview = { row ->
                when (row) {
                    is ArtistRow.AlbumEntry -> MenuPreview.Artwork(listOfNotNull(row.album.artworkUri))
                    else -> MenuPreview.Artwork(artist.covers)
                }
            },
            modifier = Modifier.fillMaxSize(),
        ) { row, _, focused ->
            when (row) {
                ArtistRow.Header -> DetailHeader(
                    artist.artworkUri,
                    artist.name,
                    albumCount(artist.albumCount),
                    listOf(songCount(artist.trackCount)),
                    round = true,
                )
                ArtistRow.AllSongs -> MenuRow("All songs", focused, leading = PodiumSymbol.Note, showChevron = false)
                is ArtistRow.AlbumEntry -> TrackRow(row.album.title, songCount(row.album.trackCount), focused, row.album.artworkUri, trailing = row.album.year?.toString())
            }
        }
    }
}

private sealed interface FavoritesRow {
    val key: String

    enum class Command : FavoritesRow {
        Play, Shuffle, Search, Clear, Select, NoResults;
        override val key get() = name
    }

    data class Song(val track: Track) : FavoritesRow {
        override val key get() = "song:${track.id.value}"
    }
}

@Composable
internal fun FavoritesScreen(
    songs: List<Track>,
    playable: List<Track>,
    loading: Boolean,
    controls: CollectionControls,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onUnlike: (Track) -> Unit,
    showSourceOptions: (Track, List<MenuAction>?) -> Boolean,
    unavailableLabel: (Track) -> String,
    playlists: PlaylistRepository,
    selectionOperations: com.mochyy.mochymusic.db.CollectionSelection,
    onRemoveSelection: suspend (List<Track>) -> Int,
    onCreateWithSelection: (List<app.podium.core.model.TrackId>, VintageSelectionResume) -> Unit,
    restoredSelection: VintageSelectionResume?,
    onSelectionRestored: () -> Unit,
    selectionAccount: String,
) {
    val title = uiText("Favorites")
    var selecting by remember(selectionAccount) { mutableStateOf(false) }
    var searching by remember(selectionAccount) { mutableStateOf(false) }
    var query by remember(selectionAccount) { mutableStateOf("") }
    var marked by remember(selectionAccount) { mutableStateOf(emptySet<String>()) }
    LaunchedEffect(restoredSelection) {
        if (restoredSelection != null) {
            query = restoredSelection.query.orEmpty()
            searching = restoredSelection.query != null
            marked = restoredSelection.entryIds
            selecting = true
            onSelectionRestored()
        }
    }

    val visible = remember(songs, query) {
        if (query.isEmpty()) songs else songs.filter { track ->
            matchesCollectionQuery(query, track.title, track.artists.asSequence().map { it.name })
        }
    }
    val visiblePlayable = remember(visible, playable, query) {
        if (query.isEmpty()) playable else {
            val visibleIds = visible.mapTo(HashSet()) { it.id }
            playable.filter { it.id in visibleIds }
        }
    }
    val indexes = remember(visiblePlayable) { visiblePlayable.mapIndexed { index, track -> track.id to index }.toMap() }
    val focus = rememberFocusListState("favorites:$selectionAccount")
    val menu = songMenu(onPlayNext, onAddToQueue, trackActions = { track ->
        listOf(MenuAction("Remove from favorites") { onUnlike(track) })
    })
    val selectedTrackMenu = nativeSongMenu(onPlayNext, onAddToQueue, includePicker = false)
    if (selecting) {
        VintageCollectionSelection(
            collectionTitle = title, playlistId = null, entries = visible,
            keyOf = { it.id.value }, songOf = { it },
            playlists = playlists, operations = selectionOperations,
            onRemove = onRemoveSelection,
            onIndividual = { track, actions ->
                if (!showSourceOptions(track, actions)) selectedTrackMenu(track, actions)
            },
            checked = marked,
            onCheckedChange = { marked = it },
            onCreate = { tracks, entries ->
                onCreateWithSelection(tracks, VintageSelectionResume(entries, query.takeIf { searching }))
            },
            onClose = {
                selecting = false
                marked = emptySet()
            },
        )
        return
    }
    if (songs.isEmpty() && !searching) {
        if (loading) LoadingScreen()
        else EmptyState(PodiumSymbol.Favorite, "No favorites yet", "On Now Playing, choose the heart or More to add a song.")
        return
    }

    val searchFocus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var requestSearch by remember { mutableStateOf(false) }
    if (searching) KeyboardAwayOnLeave()

    val rows = remember(visible, visiblePlayable.isNotEmpty(), searching) {
        buildList {
            if (visiblePlayable.isNotEmpty()) {
                add(FavoritesRow.Command.Play)
                add(FavoritesRow.Command.Shuffle)
            }
            add(FavoritesRow.Command.Search)
            if (searching) add(FavoritesRow.Command.Clear)
            if (visible.isEmpty()) add(FavoritesRow.Command.NoResults)
            else {
                add(FavoritesRow.Command.Select)
                visible.mapTo(this) { FavoritesRow.Song(it) }
            }
        }
    }
    val activate: (Int) -> Unit = { index ->
        when (val row = rows.getOrNull(index)) {
            FavoritesRow.Command.Play -> controls.playOrPause(visiblePlayable, title)
            FavoritesRow.Command.Shuffle -> controls.toggleShuffle()
            FavoritesRow.Command.Search -> {
                searching = true
                requestSearch = true
            }
            FavoritesRow.Command.Clear -> {
                focusManager.clearFocus(force = true)
                keyboard?.hide()
                query = ""
                searching = false
            }
            FavoritesRow.Command.Select -> selecting = true
            is FavoritesRow.Song -> indexes[row.track.id]?.let { controls.selectTrack(visiblePlayable, it, title) }
            FavoritesRow.Command.NoResults, null -> Unit
        }
    }
    val longPress: (Int) -> Unit = { index ->
        (rows.getOrNull(index) as? FavoritesRow.Song)?.track?.let { if (!showSourceOptions(it, null)) menu(it) }
    }
    ListInputEffect(focus, onActivate = activate, onLongPress = longPress)
    FocusList(
        items = rows,
        state = focus,
        key = FavoritesRow::key,
        contentPadding = LocalScreenInsets.current.listPadding(),
        onActivate = activate,
        onLongPress = longPress,
        focusable = { it != FavoritesRow.Command.NoResults },
        preview = { row -> MenuPreview.Artwork(listOfNotNull((row as? FavoritesRow.Song)?.track?.artwork?.uri)) },
        modifier = Modifier.fillMaxSize(),
    ) { row, _, focused ->
        when (row) {
            FavoritesRow.Command.Play -> MenuRow(if (controls.playing) "Pause" else "Play", focused,
                showChevron = false, leading = if (controls.playing) PodiumSymbol.Pause else PodiumSymbol.Play)
            FavoritesRow.Command.Shuffle -> MenuRow("Shuffle", focused, showChevron = false, leading = PodiumSymbol.Shuffle,
                value = uiText(if (controls.shuffled) "On" else "Off"))
            FavoritesRow.Command.Search -> {
                val label = stringResource(R.string.search)
                if (searching) {
                    PaperTextField(query, { query = it }, searchFocus, { focusManager.clearFocus() },
                        placeholder = label, description = label, action = KeyboardAction.SEARCH)
                    LaunchedEffect(requestSearch) {
                        if (requestSearch) {
                            searchFocus.requestFocus()
                            keyboard?.show()
                            requestSearch = false
                        }
                    }
                } else MenuRow(label, focused, leading = PodiumSymbol.Search, localizeLabel = false)
            }
            FavoritesRow.Command.Clear -> MenuRow(
                stringResource(R.string.settings_clear_search), focused, showChevron = false, localizeLabel = false,
            )
            FavoritesRow.Command.Select -> MenuRow(stringResource(R.string.pc_mode_select), focused, localizeLabel = false)
            FavoritesRow.Command.NoResults -> MenuRow(
                stringResource(R.string.no_results_found), focused, enabled = false, showChevron = false, localizeLabel = false,
            )
            is FavoritesRow.Song -> row.track.let { track ->
                TrackRow(track.title, track.artistDisplay, focused, track.artwork?.uri, trailing = formatDuration(track.durationMs),
                    note = if (track.id in indexes) null else unavailableLabel(track))
            }
        }
    }
}

/**
 * Cover Flow (D-29): album covers as the whole screen. The centre cover faces you; its neighbours
 * stand angled to either side like a record rack, smaller and dimmer with distance. Matte around
 * the art — no reflections, no glow. The Wheel moves through it; Center opens the album; drag or
 * tap works too.
 */
@Composable
fun CoverFlowScreen(repository: LibraryRepository, onOpen: (AlbumId) -> Unit) {
    val copyLanguage = LocalAppLanguage.current
    // By artist, then album (D-84), like the album browsing order; the Albums list stays by title. Ordered
    // off the main thread, so opening and closing never wait on it; the last order shows meanwhile.
    val loaded = rememberLoaded(repository, initial = CoverFlowMemo.get(repository)?.let(::Loaded)) {
        repository.albums()
            .map { coverFlowOrder(it).also { ordered -> CoverFlowMemo.put(repository, ordered) } }
            .flowOn(Dispatchers.Default)
    }
    val loading = loaded == null
    val albums = loaded?.value.orEmpty()
    val insets = LocalScreenInsets.current
    val colors = PodiumTheme.colors
    val type = PodiumTheme.type
    val motion = PodiumTheme.motion
    val focus = rememberFocusListState("coverflow")
    SideEffect { focus.itemCount = albums.size }
    ListInputEffect(focus, onActivate = { albums.getOrNull(it)?.let { a -> onOpen(a.id) } })
    if (loading) return
    if (albums.isEmpty()) {
        EmptyState(PodiumSymbol.Album, "No albums yet", noMusic(repository))
        return
    }

    val position = remember { Animatable(focus.focusedIndex.toFloat()) }
    val scope = rememberCoroutineScope()
    // As a miniature (the column before an album), rest on the album that was opened.
    LocalMiniatureFocusKey.current?.let { key ->
        LaunchedEffect(albums, key) {
            val i = albums.indexOfFirst { it.id.value == key }
            if (i >= 0) {
                focus.focus(i)
                position.snapTo(i.toFloat())
            }
        }
    }
    LaunchedEffect(focus.focusedIndex) {
        val target = focus.focusedIndex.toFloat()
        if (motion.reduced) position.snapTo(target) else position.animateTo(target, spring(dampingRatio = 0.92f, stiffness = 380f))
    }

    BoxWithConstraints(Modifier.fillMaxSize().padding(top = insets.top, bottom = insets.bottom)) {
        val cover = minOf(maxWidth * 0.5f, maxHeight * 0.58f)
        val stageY = (maxHeight - cover) * 0.38f
        val spacingPx = cover.value * 0.62f
        // Which covers exist changes only when the middle one does; where each one is, how far it's
        // turned and how dim, are read while drawing — the stage never recomposes per frame (D-65).
        val middle by remember { derivedStateOf { position.value.roundToInt() } }
        val pxPerDp = LocalDensity.current.density
        Box(
            Modifier
                .fillMaxWidth()
                .height(cover)
                .offset(y = stageY)
                .draggable(
                    state = rememberDraggableState { dx ->
                        val next = (position.value - dx / (spacingPx * pxPerDp)).coerceIn(0f, albums.lastIndex.toFloat())
                        scope.launch(start = CoroutineStart.UNDISPATCHED) { position.snapTo(next) }
                    },
                    orientation = Orientation.Horizontal,
                    onDragStopped = { pixelsPerSecond ->
                        // A flick carries on to the cover it was heading for, keeping its speed; a
                        // finger that stopped before lifting settles on the nearest.
                        val speed = -pixelsPerSecond / (spacingPx * pxPerDp)
                        val target = (position.value + speed * FLING_SECONDS).roundToInt().coerceIn(0, albums.lastIndex)
                        scope.launch { position.animateTo(target.toFloat(), spring(dampingRatio = 0.92f, stiffness = 380f), initialVelocity = speed) }
                        focus.focus(target)
                    },
                ),
        ) {
            val window = (middle - 4)..(middle + 4)
            for (i in window) {
                val album = albums.getOrNull(i) ?: continue
                Box(
                    Modifier
                        .zIndex(-abs(i - middle).toFloat())
                        .align(Alignment.Center)
                        .size(cover)
                        .graphicsLayer {
                            val d = i - position.value
                            val near = d.coerceIn(-1f, 1f)
                            // Within one step the cover travels to its slot; beyond, neighbours stack closer.
                            val x = if (abs(d) <= 1f) d * spacingPx else sign(d) * (spacingPx + (abs(d) - 1f) * cover.value * 0.24f)
                            translationX = x * density
                            rotationY = -near * 58f
                            cameraDistance = 14f * density
                            val s = 1f - 0.16f * abs(near)
                            scaleX = s
                            scaleY = s
                            alpha = (1f - (abs(d) - 2.5f).coerceAtLeast(0f)).coerceIn(0f, 1f)
                        }
                        .pointerInput(i) {
                            detectTapGestures { if (i == focus.focusedIndex) onOpen(album.id) else focus.focus(i) }
                        }
                        .semantics { contentDescription = copyLanguage.text("${album.title} by ${album.artist}") },
                ) {
                    ArtworkImage(album.artworkUri, cover, fallbackText = album.title, modifier = Modifier.fillMaxSize())
                }
            }
        }
        val current = albums.getOrNull(focus.focusedIndex)
        AnimatedContent(
            targetState = current,
            transitionSpec = { fadeIn(tween(if (motion.reduced) 0 else 200)) togetherWith fadeOut(tween(if (motion.reduced) 0 else 120)) },
            modifier = Modifier.align(Alignment.TopCenter).offset(y = stageY + cover + Spacing.l).padding(horizontal = Spacing.xl),
            label = "coverFlowTitle",
        ) { album ->
            if (album != null) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    PodiumText(album.title, illuminated(type.rowFocused, true), colors.labelPrimary, textAlign = TextAlign.Center)
                    PodiumText(album.artist, type.rowSecondary, colors.labelSecondary, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

/** How far ahead a Cover Flow flick looks along its speed. */
private const val FLING_SECONDS = 0.15f
