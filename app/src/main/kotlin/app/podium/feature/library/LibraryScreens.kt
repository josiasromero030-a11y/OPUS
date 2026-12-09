package app.podium.feature.library

import app.podium.core.designsystem.i18n.uiText

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.podium.core.designsystem.component.FocusList
import app.podium.core.designsystem.component.ListInputEffect
import app.podium.core.designsystem.component.LoadingScreen
import app.podium.core.designsystem.component.LocalScreenInsets
import app.podium.core.designsystem.component.MenuPreview
import app.podium.core.designsystem.component.MenuRow
import app.podium.core.designsystem.component.MessageState
import app.podium.core.designsystem.component.TrackRow
import app.podium.core.designsystem.component.formatDuration
import app.podium.core.designsystem.symbol.PodiumSymbol
import app.podium.core.interaction.rememberFocusListState
import app.podium.core.model.Track
import app.podium.sources.api.CapabilityAction

/** A menu entry: its label, what its next column looks like, and what choosing it does. */
private data class MenuEntry(
    val label: String,
    val preview: MenuPreview,
    val action: () -> Unit,
    val leading: PodiumSymbol? = null,
    val chevron: Boolean = true,
)

@Composable
private fun PaperMenu(entries: List<MenuEntry>, stateKey: String) {
    val focus = rememberFocusListState(stateKey)
    ListInputEffect(focus, onActivate = { entries[it].action() })
    FocusList(
        items = entries,
        state = focus,
        key = { it.label },
        contentPadding = LocalScreenInsets.current.listPadding(),
        onActivate = { entries[it].action() },
        preview = { it.preview },
        modifier = Modifier.fillMaxSize(),
    ) { entry, _, focused ->
        MenuRow(entry.label, focused, leading = entry.leading, showChevron = entry.chevron)
    }
}

/**
 * The main menu (navigation-map.md §1, D-29), on the paper like every list: the focused item's
 * next column is previewed beyond the arc. Only implemented destinations appear — nothing faked.
 */
@Composable
fun HomeScreen(
    repository: LibraryRepository,
    nowPlayingArtwork: String?,
    nowPlayingActive: Boolean,
    onMusic: () -> Unit,
    onRecentlyPlayed: () -> Unit,
    onNowPlaying: () -> Unit,
    onSettings: () -> Unit,
    /** ONLINE (D-34), when an online source is connected; [onlineArtwork] previews it. */
    onOnline: (() -> Unit)? = null,
    onlineArtwork: List<String> = emptyList(),
    onFavorites: () -> Unit = {},
) {
    val songs by repository.songs.collectAsStateWithLifecycle()
    val tracks = (songs as? LibraryState.Ready)?.tracks.orEmpty()
    val art = remember(tracks) { LibraryIndex.artwork(tracks) }
    val entries = buildList {
        add(MenuEntry("Favorites", MenuPreview.None, onFavorites))
        add(MenuEntry("Now Playing", MenuPreview.Artwork(listOfNotNull(nowPlayingArtwork)), onNowPlaying))
        if (onOnline != null) add(MenuEntry("Online", if (onlineArtwork.isEmpty()) MenuPreview.None else MenuPreview.Carousel(onlineArtwork), onOnline))
        add(MenuEntry(localMusicLabel(), MenuPreview.Artwork(art), onMusic))
        add(MenuEntry(vintageRecentlyPlayedLabel(), MenuPreview.None, onRecentlyPlayed))
        add(MenuEntry("Settings", MenuPreview.Instrument, onSettings))
    }
    PaperMenu(entries, "home")
}

@Composable
fun vintageRecentlyPlayedLabel(): String =
    if (app.podium.core.designsystem.i18n.LocalAppLanguage.current == app.podium.core.designsystem.i18n.AppLanguage.SPANISH)
        "Escuchado reciente" else "Recently played"

/** The Music menu. Sources that need the user (e.g. permission) offer their action first. */
@Composable
fun MusicScreen(
    repository: LibraryRepository,
    onCoverFlow: () -> Unit,
    onAlbums: () -> Unit,
    onArtists: () -> Unit,
    onPlaylists: () -> Unit,
    onSongs: () -> Unit,
    onSourceAction: (CapabilityAction) -> Unit,
) {
    val songs by repository.songs.collectAsStateWithLifecycle()
    val actions by repository.pendingActions.collectAsStateWithLifecycle()
    val tracks = (songs as? LibraryState.Ready)?.tracks.orEmpty()
    val albums by remember(repository) { repository.albums() }.collectAsStateWithLifecycle(initialValue = emptyList())
    val albumArt = remember(albums) { albums.mapNotNull { it.artworkUri }.take(10) }
    val songArt = remember(tracks) { LibraryIndex.artwork(tracks) }
    val entries = buildList {
        actions.forEach { add(MenuEntry(it.note, MenuPreview.None, { onSourceAction(it.action) }, leading = PodiumSymbol.Lock, chevron = false)) }
        add(MenuEntry("Cover Flow", MenuPreview.Carousel(albumArt), onCoverFlow))
        add(MenuEntry("Collections", MenuPreview.Artwork(albumArt), onAlbums))
        add(MenuEntry("Artists", MenuPreview.None, onArtists))
        add(MenuEntry("Playlists", MenuPreview.None, onPlaylists))
        add(MenuEntry("Songs", MenuPreview.Artwork(songArt), onSongs))
    }
    PaperMenu(entries, "music")
}

/**
 * Every song from every library source, A to Z. Center plays the list from the focused song;
 * long-press Center offers Play next / Add to Up Next.
 */
@Composable
fun SongsScreen(
    repository: LibraryRepository,
    onPlay: (tracks: List<Track>, index: Int) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
) {
    val state by repository.songs.collectAsStateWithLifecycle()
    val actions by repository.pendingActions.collectAsStateWithLifecycle()
    val tracks = (state as? LibraryState.Ready)?.tracks.orEmpty()
    VintageSongList(tracks, "songs", state is LibraryState.Loading, "No songs yet",
        noMusicMessage(actions.isNotEmpty()), onPlay, onPlayNext, onAddToQueue)
}

@Composable
fun VintageSongList(
    tracks: List<Track>,
    stateKey: String,
    loading: Boolean,
    emptyTitle: String,
    emptyMessage: String,
    onPlay: (List<Track>, Int) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
) {
    val insets = LocalScreenInsets.current
    val focus = rememberFocusListState(stateKey)
    val menu = songMenu(onPlayNext, onAddToQueue)
    val showMenu: (Int) -> Unit = { index -> tracks.getOrNull(index)?.let(menu) }
    ListInputEffect(focus, onActivate = { onPlay(tracks, it) }, onLongPress = showMenu)

    when {
        loading -> LoadingScreen("Reading your music")
        tracks.isEmpty() -> Box(Modifier.fillMaxSize().padding(top = insets.top, bottom = insets.bottom), contentAlignment = Alignment.Center) {
            MessageState(PodiumSymbol.Note, emptyTitle, emptyMessage)
        }
        else -> FocusList(
            items = tracks,
            state = focus,
            key = { it.id.value },
            contentPadding = insets.listPadding(),
            onActivate = { onPlay(tracks, it) },
            onLongPress = showMenu,
            preview = { track -> MenuPreview.Artwork(listOfNotNull(track.artwork?.uri)) },
            modifier = Modifier.fillMaxSize(),
        ) { track, _, focused ->
            TrackRow(
                title = track.title,
                subtitle = track.artistDisplay,
                focused = focused,
                artworkUri = track.artwork?.uri,
                trailing = formatDuration(track.durationMs),
            )
        }
    }
}


/** Local catalogue label; the navigation destination and repository stay unchanged. */
@Composable
fun localMusicLabel(): String = uiText("Local Music")
