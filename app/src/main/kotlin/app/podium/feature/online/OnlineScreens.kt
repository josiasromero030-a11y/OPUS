package app.podium.feature.online

import app.podium.player.api.CollectionControls
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.podium.core.common.Outcome
import app.podium.core.designsystem.component.FocusList
import app.podium.core.designsystem.component.ListInputEffect
import app.podium.core.designsystem.component.LoadingScreen
import app.podium.core.designsystem.component.LocalScreenInsets
import app.podium.core.designsystem.component.MenuPreview
import app.podium.core.designsystem.component.MenuRow
import app.podium.core.designsystem.component.TrackRow
import app.podium.core.designsystem.symbol.PodiumSymbol
import app.podium.core.designsystem.i18n.uiText
import app.podium.core.interaction.rememberFocusListState
import app.podium.core.model.Track
import app.podium.sources.api.ArtistSummary
import app.podium.sources.api.PlaylistSummary
import app.podium.sources.api.Shelf
import kotlinx.coroutines.launch

/**
 * The ONLINE section (D-34): a separate world on the same paper. Its menu shows only what the
 * connected online source supports — no dead rows.
 */
@Composable
fun OnlineScreen(place: OnlinePlace, repository: OnlineRepository, actions: OnlineActions, navigate: (OnlinePlace) -> Unit, back: () -> Unit, controls: CollectionControls? = null, onImportPlaylist: (() -> Unit)? = null) {
    TrackPlaylists(repository)
    when (place) {
        OnlinePlace.Menu -> OnlineMenuScreen(repository, actions, navigate)
        OnlinePlace.Home -> OnlineHomeScreen(repository, navigate)
        OnlinePlace.Explore -> OnlineExploreScreen(repository, navigate)
        OnlinePlace.Search -> OnlineSearchScreen(repository, actions, navigate)
        OnlinePlace.Liked -> OnlineLikedScreen(repository, actions, navigate, controls)
        OnlinePlace.Playlists -> OnlinePlaylistsScreen(repository, navigate, onImportPlaylist)
        OnlinePlace.SongStations -> OnlineRadioScreen(repository, actions)
        OnlinePlace.RecommendedAlbums -> OnlineRecommendationsMenu(repository, navigate, albums = true)
        OnlinePlace.RecommendedPlaylists -> OnlineRecommendationsMenu(repository, navigate, albums = false)
        OnlinePlace.Radio -> if (app.podium.core.designsystem.component.LocalModernInterface.current) OnlineRadioScreen(repository, actions) else OnlineRadioGroup(repository, navigate)
        OnlinePlace.LiveRadio -> OnlineLiveRadioScreen(repository, navigate)
        is OnlinePlace.LiveGenre -> OnlineLiveGenreScreen(place.name, repository, actions, navigate)
        OnlinePlace.History -> if (repository.status.value?.canHistory == true) OnlineAccountHistoryScreen(repository, actions, navigate) else OnlineHistoryScreen(repository, actions, navigate)
        OnlinePlace.Recent -> OnlineHistoryScreen(repository, actions, navigate)
        OnlinePlace.Library -> OnlineLibraryScreen(repository, actions, navigate)
        OnlinePlace.LibraryPlaylists -> OnlineLibraryPlaylistsScreen(repository, navigate)
        OnlinePlace.LibraryAlbums -> OnlineLibraryAlbumsScreen(repository, navigate)
        OnlinePlace.LibraryArtists -> OnlineLibraryArtistsScreen(repository, navigate)
        is OnlinePlace.Shelf -> OnlineShelfScreen(place, repository, actions, navigate)
        is OnlinePlace.Genre -> OnlineGenreScreen(place.name, repository, actions, navigate)
        is OnlinePlace.Artist -> OnlineArtistScreen(place, repository, actions, navigate)
        is OnlinePlace.Collection -> OnlineCollectionScreen(place, repository, actions, navigate, controls)
        is OnlinePlace.MyPlaylist -> OnlineMyPlaylistScreen(place, repository, actions, navigate, controls)
        is OnlinePlace.NamePlaylist -> OnlineNamePlaylistScreen(place, repository, back)
    }
}

@Composable
fun OnlineMenuScreen(repository: OnlineRepository, actions: OnlineActions, navigate: (OnlinePlace) -> Unit) {
    val status by repository.status.collectAsStateWithLifecycle()
    val current = status
    if (current == null) {
        OnlineMessage(null)
        return
    }
    val shelves = rememberRemote(current) { if (current.canBrowse) repository.shelves() else Outcome.Success(emptyList()) }
    val modern = app.podium.core.designsystem.component.LocalModernInterface.current
    val liked = if (modern) repository.likedTracks.collectAsStateWithLifecycle(initialValue = emptyList()).value else emptyList()
    val playlists = if (modern) repository.playlists.collectAsStateWithLifecycle(initialValue = emptyList()).value else emptyList()
    val recent by repository.recentlyPlayed.collectAsStateWithLifecycle(initialValue = emptyList())
    val trending = (shelves as? Remote.Ready)?.value.orEmpty()
    val trendingArt = trending.flatMap { shelfCovers(it) }.distinct().take(10)
    val account = current.account
    val entries = buildList {
        val search = OnlineEntry("Search", MenuPreview.Instrument, leading = PodiumSymbol.Search) { navigate(OnlinePlace.Search) }
        if (!modern && current.canSearch) add(search)
        if (current.canBrowse) add(OnlineEntry("Home", MenuPreview.Carousel(trendingArt)) { navigate(OnlinePlace.Home) })
        if (modern && current.canBrowse && current.canExplore) add(OnlineEntry("Explore", MenuPreview.Artwork(trending.drop(1).flatMap { shelfCovers(it) }.distinct().take(8))) { navigate(OnlinePlace.Explore) })
        if (modern && current.canSearch) add(search)
        if (modern) add(OnlineEntry("Library", if (liked.isEmpty()) MenuPreview.None else MenuPreview.Artwork(covers(liked)),
            value = playlists.size.takeIf { it > 0 && !current.canLibrary }?.toString()) { navigate(OnlinePlace.Library) })
        if (current.canRecommend || (!modern && current.canLiveRadio)) add(OnlineEntry("Radio", MenuPreview.Carousel(covers(recent).ifEmpty { trendingArt.reversed() })) { navigate(OnlinePlace.Radio) })
        if (modern && current.canLiveRadio) add(OnlineEntry("Live radio", MenuPreview.Instrument) { navigate(OnlinePlace.LiveRadio) })
        if (modern) add(OnlineEntry("History", if (recent.isEmpty()) MenuPreview.None else MenuPreview.Artwork(covers(recent))) { navigate(OnlinePlace.History) })
        if (modern && account != null && !account.signedIn) {
            add(
                OnlineEntry(
                    when (account.state) {
                        AccountState.EXPIRED -> "Sign in again"
                        AccountState.SIGNING_IN -> "Signing in"
                        else -> "Sign in"
                    },
                    MenuPreview.None,
                    leading = PodiumSymbol.Artist,
                    chevron = false,
                ) { if (account.state != AccountState.SIGNING_IN) actions.signIn() },
            )
        }
    }
    OnlinePaperMenu(entries, "online-menu")
}

private fun shelfCovers(shelf: Shelf): List<String> =
    covers(shelf.tracks) + shelf.playlists.mapNotNull { it.artwork?.uri }

/**
 * ONLINE ▸ Home: the source's own shelves (trending, underground, popular playlists…) and the
 * listener's (recently played, liked, playlists). Each previews its artwork beyond the arc.
 */
@Composable
fun OnlineHomeScreen(repository: OnlineRepository, navigate: (OnlinePlace) -> Unit) {
    val modern = app.podium.core.designsystem.component.LocalModernInterface.current
    val shelves = rememberRemote(Unit) { repository.shelves() }
    val liked by repository.likedTracks.collectAsStateWithLifecycle(initialValue = emptyList())
    val recent by repository.recentlyPlayed.collectAsStateWithLifecycle(initialValue = emptyList())
    when (shelves) {
        Remote.Loading -> LoadingScreen()
        is Remote.Failed -> OnlineMessage(shelves.error)
        is Remote.Ready -> {
            val entries = buildList {
                if (!modern && repository.status.value?.canExplore == true) add(OnlineEntry("Explore", MenuPreview.None) { navigate(OnlinePlace.Explore) })
                val collectionShelves = shelves.value.filter { it.playlists.isNotEmpty() && it.tracks.isEmpty() }
                shelves.value.filter { modern || it !in collectionShelves }.forEach { shelf ->
                    add(
                        OnlineEntry(shelf.title, MenuPreview.Carousel(shelfCovers(shelf).take(12)), localizeLabel = false) {
                            navigate(OnlinePlace.Shelf(shelf.id, shelf.title))
                        },
                    )
                }
                if (!modern && collectionShelves.any { it.playlists.any { p -> p.isAlbum } }) add(OnlineEntry("Recommended albums", MenuPreview.None) { navigate(OnlinePlace.RecommendedAlbums) })
                if (!modern && collectionShelves.any { it.playlists.any { p -> !p.isAlbum } }) add(OnlineEntry("Recommended playlists", MenuPreview.None) { navigate(OnlinePlace.RecommendedPlaylists) })
                if (!modern || recent.isNotEmpty()) add(OnlineEntry("Recently played", MenuPreview.Artwork(covers(recent))) { navigate(OnlinePlace.Recent) })
                if (modern && liked.isNotEmpty()) add(OnlineEntry("Your liked songs", MenuPreview.Artwork(covers(liked))) { navigate(OnlinePlace.Liked) })
                if (modern) add(OnlineEntry("Your playlists", MenuPreview.None) { navigate(OnlinePlace.Playlists) })
            }
            OnlinePaperMenu(entries, "online-home")
        }
    }
}

/** One shelf, paged as the focus nears the end. Songs play from the one chosen; playlists open. */
@Composable
fun OnlineShelfScreen(place: OnlinePlace.Shelf, repository: OnlineRepository, actions: OnlineActions, navigate: (OnlinePlace) -> Unit) {
    val tracks = remember(place.id) { mutableStateListOf<Track>() }
    val playlists = remember(place.id) { mutableStateListOf<PlaylistSummary>() }
    val artists = remember(place.id) { mutableStateListOf<ArtistSummary>() }
    var offset by remember(place.id) { mutableStateOf(0) }
    var state by remember(place.id) { mutableStateOf<Remote<Unit>>(Remote.Loading) }
    var exhausted by remember(place.id) { mutableStateOf(false) }
    var loading by remember(place.id) { mutableStateOf(false) }
    var failed by remember(place.id) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val loadMore: () -> Unit = {
        if (!loading && !exhausted) {
            loading = true
            failed = false
            scope.launch {
                try {
                    when (val result = repository.shelf(place.id, offset, PAGE)) {
                        is Outcome.Success -> {
                            val page = result.value
                            tracks += page.tracks.filter { item -> tracks.none { it.id == item.id } }
                            playlists += page.playlists.filter { item -> playlists.none { it.id == item.id } }
                            artists += page.artists.filter { item -> artists.none { it.id == item.id } }
                            val received = page.tracks.size + page.playlists.size + page.artists.size
                            offset += received
                            exhausted = received < PAGE
                            state = Remote.Ready(Unit)
                        }
                        is Outcome.Failure -> {
                            failed = true
                            if (offset == 0) state = Remote.Failed(result.error)
                        }
                    }
                } finally {
                    loading = false
                }
            }
        }
    }
    LaunchedEffect(place.id) { loadMore() }
    val retry = if (failed) listOf(Lead(uiText("Retry"), null, action = loadMore)) else emptyList()
    when (val result = state) {
        Remote.Loading -> LoadingScreen()
        is Remote.Failed -> OnlineMessage(result.error)
        is Remote.Ready -> OnlineTrackList(
            tracks, "shelf:${place.id}", place.title, repository, actions, navigate,
            onNearEnd = loadMore, exhausted = exhausted || failed, playlists = playlists, artists = artists,
            tail = retry,
        )
    }
}

/** ONLINE ▸ Explore: the source's genres, most popular first. */
@Composable
fun OnlineExploreScreen(repository: OnlineRepository, navigate: (OnlinePlace) -> Unit) {
    val genres = rememberRemote(Unit) { repository.genres() }
    when (genres) {
        Remote.Loading -> LoadingScreen()
        is Remote.Failed -> OnlineMessage(genres.error)
        is Remote.Ready -> OnlinePaperMenu(genres.value.map { g -> OnlineEntry(g, MenuPreview.None) { navigate(OnlinePlace.Genre(g)) } }, "online-explore")
    }
}

/** A genre: its radio first, then its music as the source ranks it. */
@Composable
fun OnlineGenreScreen(genre: String, repository: OnlineRepository, actions: OnlineActions, navigate: (OnlinePlace) -> Unit) {
    val status by repository.status.collectAsStateWithLifecycle()
    val tracks = remember(genre) { mutableStateListOf<Track>() }
    var state by remember(genre) { mutableStateOf<Remote<Unit>>(Remote.Loading) }
    var exhausted by remember(genre) { mutableStateOf(false) }
    var loading by remember(genre) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val loadMore: () -> Unit = {
        if (!loading && !exhausted) {
            loading = true
            scope.launch {
                when (val r = repository.genre(genre, tracks.size, PAGE)) {
                    is Outcome.Success -> {
                        val fresh = r.value.filter { t -> tracks.none { it.id == t.id } }
                        tracks += fresh
                        if (fresh.isEmpty()) exhausted = true
                        state = Remote.Ready(Unit)
                    }
                    is Outcome.Failure -> if (tracks.isEmpty()) state = Remote.Failed(r.error) else exhausted = true
                }
                loading = false
            }
        }
    }
    LaunchedEffect(genre) { loadMore() }
    when (val s = state) {
        Remote.Loading -> LoadingScreen()
        is Remote.Failed -> OnlineMessage(s.error)
        is Remote.Ready -> OnlineTrackList(
            tracks, "genre:$genre", genre, repository, actions, navigate,
            lead = if (status?.canRecommend == true) listOf(Lead("$genre radio", PodiumSymbol.PlaylistPlay) { actions.startGenreRadio(genre) }) else emptyList(),
            onNearEnd = loadMore, exhausted = exhausted,
        )
    }
}

@Composable
fun OnlineLikedScreen(repository: OnlineRepository, actions: OnlineActions, navigate: (OnlinePlace) -> Unit, controls: CollectionControls? = null) {
    // Signed in, the account's likes are fetched again when the list opens (they may have changed elsewhere).
    LaunchedEffect(Unit) { repository.refreshLibrary() }
    val liked by repository.likedTracks.collectAsStateWithLifecycle(initialValue = null)
    val songs = liked ?: return
    if (songs.isEmpty()) {
        CenteredMessage(PodiumSymbol.Favorite, "No liked songs yet", "Hold Center on an online song and choose Like.")
        return
    }
    OnlineTrackList(
        songs, "online-liked", "Liked songs", repository, actions, navigate,
        lead = listOf(Lead("Shuffle", PodiumSymbol.Shuffle, value = controls?.let { if (it.shuffled) "On" else "Off" }) {
            controls?.toggleShuffle?.invoke() ?: actions.shuffle(songs, "Liked songs")
        }),
        onSelectTrack = controls?.selectTrack ?: actions::play,
    )
}

@Composable
fun OnlineHistoryScreen(repository: OnlineRepository, actions: OnlineActions, navigate: (OnlinePlace) -> Unit) {
    val recent by repository.recentlyPlayed.collectAsStateWithLifecycle(initialValue = null)
    val songs = recent ?: return
    if (songs.isEmpty()) {
        CenteredMessage(PodiumSymbol.ListOrder, "Nothing played yet", "Online songs Podium plays appear here, newest first.")
        return
    }
    val overlayHost = overlay()
    OnlineTrackList(
        songs, "online-history", "Played on Podium", repository, actions, navigate,
        lead = listOf(
            Lead("Clear history", null) {
                overlayHost.show(
                    app.podium.core.designsystem.component.MenuSpec(
                        "Clear what Podium played?",
                        listOf(
                            app.podium.core.designsystem.component.MenuAction("Clear history") { repository.clearHistory() },
                            app.podium.core.designsystem.component.MenuAction("Keep it") {},
                        ),
                    ),
                )
            },
        ),
    )
}

/** ONLINE ▸ Radio: from what's playing, from songs you played, or from a genre. */
@Composable
fun OnlineRadioScreen(repository: OnlineRepository, actions: OnlineActions) {
    val nowPlaying by actions.nowPlaying.collectAsStateWithLifecycle()
    val recent by repository.recentlyPlayed.collectAsStateWithLifecycle(initialValue = emptyList())
    val genres = rememberRemote(Unit) { repository.genres() }
    val entries = buildList {
        // Two songs may share a title (a song and its video): each entry is keyed by its song.
        nowPlaying?.let { t -> add(OnlineEntry("From ${t.title}", MenuPreview.Artwork(listOfNotNull(t.artwork?.uri)), chevron = false, key = "radio:${t.id.value}") { actions.startRadio(t) }) }
        recent.filter { it.id != nowPlaying?.id }.distinctBy { it.id }.take(6).forEach { t ->
            add(OnlineEntry("From ${t.title}", MenuPreview.Artwork(listOfNotNull(t.artwork?.uri)), chevron = false, key = "radio:${t.id.value}") { actions.startRadio(t) })
        }
        (genres as? Remote.Ready)?.value?.take(10)?.forEach { g ->
            add(OnlineEntry("$g radio", MenuPreview.None, chevron = false) { actions.startGenreRadio(g) })
        }
    }
    if (entries.isEmpty()) {
        if (genres is Remote.Failed) OnlineMessage(genres.error)
        return
    }
    OnlinePaperMenu(entries, "online-radio")
}

/** ONLINE ▸ Live radio (D-90): the genres; each opens the stations live in it now. */
@Composable
fun OnlineLiveRadioScreen(repository: OnlineRepository, navigate: (OnlinePlace) -> Unit) {
    val genres = rememberRemote(Unit) { repository.liveGenres() }
    when (genres) {
        Remote.Loading -> LoadingScreen()
        is Remote.Failed -> OnlineMessage(genres.error)
        is Remote.Ready -> OnlinePaperMenu(genres.value.map { g -> OnlineEntry(g, MenuPreview.None) { navigate(OnlinePlace.LiveGenre(g)) } }, "online-live-radio")
    }
}

/**
 * A live radio genre: the stations streaming now, the most listened to first. Center tunes in;
 * the rest of the list follows, so Next goes to the next station.
 */
@Composable
fun OnlineLiveGenreScreen(genre: String, repository: OnlineRepository, actions: OnlineActions, navigate: (OnlinePlace) -> Unit) {
    val stations = rememberRemote(genre) { repository.liveStations(genre) }
    when (stations) {
        Remote.Loading -> LoadingScreen()
        is Remote.Failed -> OnlineMessage(stations.error)
        is Remote.Ready -> if (stations.value.isEmpty()) {
            CenteredMessage(PodiumSymbol.Note, "No stations live", "Nothing in $genre is live right now. Try another genre, or come back later.")
        } else {
            OnlineTrackList(stations.value, "live:$genre", "$genre live radio", repository, actions, navigate)
        }
    }
}

/** A row above a song list that isn't a song (Shuffle, Radio…). */
data class Lead(val label: String, val symbol: PodiumSymbol?, val value: String? = null, val action: () -> Unit)

private sealed interface Row {
    data class Action(val lead: Lead) : Row
    data class Song(val track: Track, val index: Int) : Row
    data class Collection(val playlist: PlaylistSummary) : Row
    data class Artist(val artist: ArtistSummary) : Row
}

/**
 * The shared online track list, optionally followed by collections and artists in the same shelf.
 * Center plays from the chosen track (the list
 * becomes the context, labelled [label]); long-press Center opens the song's menu.
 */
@Composable
fun OnlineTrackList(
    tracks: List<Track>,
    stateKey: String,
    label: String,
    repository: OnlineRepository,
    actions: OnlineActions,
    navigate: (OnlinePlace) -> Unit,
    lead: List<Lead> = emptyList(),
    onNearEnd: () -> Unit = {},
    exhausted: Boolean = true,
    playlists: List<PlaylistSummary> = emptyList(),
    artists: List<ArtistSummary> = emptyList(),
    onSelectTrack: (List<Track>, Int, String) -> Unit = actions::play,
    tail: List<Lead> = emptyList(),
) {
    val likedIds by repository.likedIds.collectAsStateWithLifecycle()
    val overlayHost = overlay()
    val scope = rememberCoroutineScope()
    val rows = remember(tracks.toList(), lead, playlists.toList(), artists.toList(), tail) {
        lead.map { Row.Action(it) } + tracks.mapIndexed { i, track -> Row.Song(track, i) } +
            playlists.map { Row.Collection(it) } + artists.map { Row.Artist(it) } + tail.map { Row.Action(it) }
    }
    val focus = rememberFocusListState(stateKey)
    val playable = remember(tracks.toList()) { tracks.filter { it.availability !is app.podium.core.model.Availability.Unavailable } }
    val activate: (Int) -> Unit = { i ->
        when (val row = rows.getOrNull(i)) {
            is Row.Action -> row.lead.action()
            is Row.Song -> playable.indexOfFirst { it.id == row.track.id }.takeIf { it >= 0 }?.let { onSelectTrack(playable, it, label) }
            is Row.Collection -> row.playlist.let { navigate(OnlinePlace.Collection(it.id, it.title, it.isAlbum)) }
            is Row.Artist -> row.artist.let { navigate(OnlinePlace.Artist(it.id, it.name)) }
            null -> Unit
        }
    }
    val longPress: (Int) -> Unit = { i ->
        (rows.getOrNull(i) as? Row.Song)?.let { showTrackMenu(overlayHost, it.track, repository, actions, scope, navigate) }
    }
    ListInputEffect(focus, onActivate = activate, onLongPress = longPress)
    PageNearEnd(focus, rows.size, exhausted, onNearEnd)
    FocusList(
        items = rows,
        state = focus,
        key = {
            when (it) {
                is Row.Action -> "lead:${it.lead.label}"
                is Row.Song -> "${it.track.id.value}#${it.index}"
                is Row.Collection -> "collection:${it.playlist.id.value}"
                is Row.Artist -> "artist:${it.artist.id.value}"
            }
        },
        contentPadding = LocalScreenInsets.current.listPadding(),
        onActivate = activate,
        onLongPress = longPress,
        preview = { row ->
            when (row) {
                is Row.Action -> MenuPreview.Carousel(covers(tracks, 10))
                is Row.Song -> MenuPreview.Artwork(listOfNotNull(row.track.artwork?.uri))
                is Row.Collection -> MenuPreview.Artwork(listOfNotNull(row.playlist.artwork?.uri))
                is Row.Artist -> row.artist.artwork?.uri?.let { MenuPreview.Artwork(listOf(it), round = true) } ?: MenuPreview.None
            }
        },
        modifier = Modifier.fillMaxSize(),
    ) { row, _, focused ->
        when (row) {
            is Row.Action -> MenuRow(row.lead.label, focused, leading = row.lead.symbol, value = row.lead.value, showChevron = false)
            is Row.Song -> OnlineTrackRow(row.track, focused, liked = row.track.id in likedIds)
            is Row.Collection -> row.playlist.let { TrackRow(it.title, it.ownerName, focused, it.artwork?.uri, trailing = it.trackCount?.toString()) }
            is Row.Artist -> OnlineArtistRow(row.artist, focused)
        }
    }
}

/** A list of playlists or albums from the source; Center opens one. */
@Composable
fun PlaylistList(playlists: List<PlaylistSummary>, stateKey: String, navigate: (OnlinePlace) -> Unit, onNearEnd: () -> Unit = {}, exhausted: Boolean = true) {
    val focus = rememberFocusListState(stateKey)
    val open: (Int) -> Unit = { i -> playlists.getOrNull(i)?.let { navigate(OnlinePlace.Collection(it.id, it.title, it.isAlbum)) } }
    ListInputEffect(focus, onActivate = open)
    PageNearEnd(focus, playlists.size, exhausted, onNearEnd)
    FocusList(
        items = playlists,
        state = focus,
        key = { it.id.value },
        contentPadding = LocalScreenInsets.current.listPadding(),
        onActivate = open,
        preview = { MenuPreview.Artwork(listOfNotNull(it.artwork?.uri)) },
        modifier = Modifier.fillMaxSize(),
    ) { p, _, focused ->
        TrackRow(p.title, p.ownerName, focused, p.artwork?.uri, trailing = p.trackCount?.toString())
    }
}

/** A list of artists; Center opens one. */
@Composable
fun ArtistList(artists: List<app.podium.sources.api.ArtistSummary>, stateKey: String, navigate: (OnlinePlace) -> Unit) {
    val focus = rememberFocusListState(stateKey)
    val open: (Int) -> Unit = { i -> artists.getOrNull(i)?.let { navigate(OnlinePlace.Artist(it.id, it.name)) } }
    ListInputEffect(focus, onActivate = open)
    FocusList(
        items = artists,
        state = focus,
        key = { it.id.value },
        contentPadding = LocalScreenInsets.current.listPadding(),
        onActivate = open,
        preview = { a -> a.artwork?.uri?.let { MenuPreview.Artwork(listOf(it), round = true) } ?: MenuPreview.None },
        modifier = Modifier.fillMaxSize(),
    ) { a, _, focused -> OnlineArtistRow(a, focused) }
}

internal const val PAGE = 25

@Composable
private fun OnlineRadioGroup(repository: OnlineRepository, navigate: (OnlinePlace) -> Unit) {
    val status by repository.status.collectAsStateWithLifecycle()
    OnlinePaperMenu(buildList {
        if (status?.canRecommend == true) add(OnlineEntry("Song stations", MenuPreview.None) { navigate(OnlinePlace.SongStations) })
        if (status?.canLiveRadio == true) add(OnlineEntry("Live radio", MenuPreview.None) { navigate(OnlinePlace.LiveRadio) })
    }, "online-radio-group")
}

@Composable
private fun OnlineRecommendationsMenu(repository: OnlineRepository, navigate: (OnlinePlace) -> Unit, albums: Boolean) {
    when (val shelves = rememberRemote(albums) { repository.shelves() }) {
        Remote.Loading -> LoadingScreen()
        is Remote.Failed -> OnlineMessage(shelves.error)
        is Remote.Ready -> OnlinePaperMenu(shelves.value.filter { it.tracks.isEmpty() && it.playlists.any { p -> p.isAlbum == albums } }.map { shelf ->
            OnlineEntry(shelf.title, MenuPreview.Carousel(shelfCovers(shelf)), localizeLabel = false) { navigate(OnlinePlace.Shelf(shelf.id, shelf.title)) }
        }, "online-recommendations-$albums")
    }
}
