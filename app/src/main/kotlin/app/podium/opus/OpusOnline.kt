package app.podium.opus

import android.content.Context
import android.os.SystemClock
import app.podium.core.common.Outcome
import app.podium.core.common.PodiumError
import app.podium.core.model.AlbumId
import app.podium.core.model.ArtistId
import app.podium.core.model.ArtworkRef
import app.podium.core.model.PlaylistId
import app.podium.core.model.Track
import app.podium.feature.online.AccountState
import app.podium.feature.online.OnlineAccount
import app.podium.feature.online.OnlinePlaylist
import app.podium.feature.online.OnlinePlaylistContents
import app.podium.feature.online.OnlinePlaylistEntry
import app.podium.feature.online.OnlineRepository
import app.podium.feature.online.OnlineStatus
import app.podium.sources.api.AlbumSummary
import app.podium.sources.api.ArtistDetail
import app.podium.sources.api.ArtistSummary
import app.podium.sources.api.HistoryEntry
import app.podium.sources.api.PlaylistDetail
import app.podium.sources.api.PlaylistSummary
import app.podium.sources.api.SearchResults
import app.podium.sources.api.Shelf
import app.podium.sources.api.ShelfPage
import com.mochyy.mochymusic.constants.AccountNameKey
import com.mochyy.mochymusic.constants.HideExplicitKey
import com.mochyy.mochymusic.constants.InnerTubeCookieKey
import com.mochyy.mochymusic.db.MusicDatabase
import com.mochyy.mochymusic.models.toMediaMetadata
import com.mochyy.mochymusic.utils.OfflineMode
import com.mochyy.mochymusic.utils.dataStore
import com.music.innertube.YouTube
import com.music.innertube.models.AlbumItem
import com.music.innertube.models.ArtistItem
import com.music.innertube.models.BrowseEndpoint
import com.music.innertube.models.PlaylistItem
import com.music.innertube.models.SongItem
import com.music.innertube.models.YTItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID
import kotlinx.coroutines.withContext

internal class OpusOnline(
    private val context: Context,
    private val database: MusicDatabase,
    private val scope: CoroutineScope,
    private val catalog: OpusTrackIndex,
    private val localPlaylists: OpusPlaylists,
    private val favorites: OpusFavorites,
) : OnlineRepository {
    private data class CatalogueSession(val cookie: String?, val hideExplicit: Boolean)
    private data class HomeShelf(val summary: Shelf, val endpoint: BrowseEndpoint?, val items: List<YTItem>)
    private data class ShelfRequest(val session: CatalogueSession, val browseId: String, val params: String?)
    private val homeShelves = CatalogueCache<CatalogueSession, List<HomeShelf>>(1, 120_000, SystemClock::elapsedRealtime)
    private val shelfItems = CatalogueCache<ShelfRequest, List<YTItem>>(12, 120_000, SystemClock::elapsedRealtime)
    private val genres = mutableMapOf<String, BrowseEndpoint>()

    val account = context.dataStore.data.map { prefs ->
        if (prefs[InnerTubeCookieKey].isNullOrBlank()) OnlineAccount(AccountState.SIGNED_OUT)
        else OnlineAccount(AccountState.SIGNED_IN, prefs[AccountNameKey])
    }.stateIn(scope, SharingStarted.Eagerly, OnlineAccount(AccountState.SIGNED_OUT))
    val accountKey = account.map { if (it.signedIn) it.name.orEmpty() else "" }
        .stateIn(scope, SharingStarted.Eagerly, "")

    override val status = account.map {
        OnlineStatus(
            canSearch = true,
            canBrowse = true,
            canRecommend = true,
            canLibrary = it.signedIn,
            canHistory = true,
            account = it,
        )
    }.stateIn<OnlineStatus?>(scope, SharingStarted.Eagerly, null)

    override fun canStartRadio(track: Track) = track.id.sourceId == OpusCatalogueSource && !OfflineMode.isOn
    override fun canRelate(artist: ArtistId) = artist.sourceId == OpusCatalogueSource && !OfflineMode.isOn

    private suspend fun catalogueSession() = context.dataStore.data.first().let {
        CatalogueSession(it[InnerTubeCookieKey], it[HideExplicitKey] == true)
    }

    private suspend fun homeShelves(session: CatalogueSession) = homeShelves.get(session) {
        YouTube.home().getOrThrow().sections.mapIndexed { index, section ->
            val endpoint = section.endpoint
            val endpointKey = endpoint?.browseId?.let { "$it/${endpoint.params.orEmpty()}" }
            val id = if (endpointKey == null) "inline-$index-${section.title}"
            else "browse-${UUID.nameUUIDFromBytes(endpointKey.toByteArray(Charsets.UTF_8))}"
            val items = section.items.filterFor(session)
            HomeShelf(
                summary = Shelf(
                    id,
                    section.title,
                    tracks = items.tracks(),
                    playlists = items.mapNotNull { it.collection() },
                    artists = items.filterIsInstance<ArtistItem>().map { it.summary() },
                    itemOrder = items.map { it.id },
                ),
                endpoint = endpoint,
                items = items,
            )
        }.also { check(session == catalogueSession()) }
    }

    override suspend fun shelves(): Outcome<List<Shelf>> = fromCatalogue {
        homeShelves(catalogueSession()).map { it.summary }
    }

    override suspend fun shelf(id: String, offset: Int, limit: Int): Outcome<ShelfPage> = fromCatalogue {
        val session = catalogueSession()
        val shelf = homeShelves(session).firstOrNull { it.summary.id == id }
        val endpoint = shelf?.endpoint
        val browseId = endpoint?.browseId
        val items = if (browseId == null) {
            shelf?.items.orEmpty()
        } else {
            shelfItems.get(ShelfRequest(session, browseId, endpoint?.params)) {
                YouTube.browse(browseId, endpoint?.params).getOrThrow()
                    .items.flatMap { it.items }.filterFor(session)
                    .also { check(session == catalogueSession()) }
            }
        }.filter { it is SongItem || it is AlbumItem || it is PlaylistItem || it is ArtistItem }
            .distinctBy { it.id }.drop(offset).take(limit)
        ShelfPage(items.tracks(), items.mapNotNull { it.collection() }, items.filterIsInstance<ArtistItem>().map { it.summary() })
    }

    private fun List<YTItem>.filterFor(session: CatalogueSession): List<YTItem> =
        if (session.hideExplicit) filterNot { it.explicit } else this

    override suspend fun genres(): Outcome<List<String>> = fromCatalogue {
        genres.clear()
        YouTube.moodAndGenres().getOrThrow().flatMap { page -> page.items }.forEach { genres[it.title] = it.endpoint }
        genres.keys.toList()
    }

    override suspend fun genre(name: String, offset: Int, limit: Int): Outcome<List<Track>> = fromCatalogue {
        val endpoint = requireNotNull(genres[name])
        filtered(YouTube.browse(requireNotNull(endpoint.browseId), endpoint.params).getOrThrow()
            .items.flatMap { it.items }).tracks().drop(offset).take(limit)
    }

    override fun search(text: String, offset: Int, limit: Int) = flow {
        emit(fromCatalogue {
            val items = filtered(YouTube.searchSummary(text).getOrThrow().summaries.flatMap { it.items }).distinctBy { it.id }
            val songs = items.tracks().drop(offset).take(limit)
            SearchResults(
                tracks = songs.filter { it.kind != app.podium.core.model.MediaKind.MUSIC_VIDEO },
                videos = songs.filter { it.kind == app.podium.core.model.MediaKind.MUSIC_VIDEO },
                albums = items.filterIsInstance<AlbumItem>().drop(offset).take(limit).map { it.summary() },
                artists = items.filterIsInstance<ArtistItem>().drop(offset).take(limit).map { it.summary() },
                playlists = items.filterIsInstance<PlaylistItem>().drop(offset).take(limit).map { it.summary() },
            )
        })
    }

    override suspend fun artist(id: ArtistId): Outcome<ArtistDetail> = fromCatalogue {
        val page = YouTube.artist(id.value.substringAfter('|')).getOrThrow()
        val items = filtered(page.sections.flatMap { it.items })
        ArtistDetail(
            page.artist.summary(),
            items.filterIsInstance<AlbumItem>().distinctBy { it.id }.map { it.summary() },
            items.tracks().distinctBy { it.id },
            items.filterIsInstance<PlaylistItem>().map { it.summary() },
            page.subscriberCountText,
            page.monthlyListenerCount,
        )
    }

    override suspend fun relatedArtists(id: ArtistId): Outcome<List<ArtistSummary>> = fromCatalogue {
        YouTube.artist(id.value.substringAfter('|')).getOrThrow().sections
            .flatMap { it.items }.filterIsInstance<ArtistItem>().distinctBy { it.id }.map { it.summary() }
    }

    override suspend fun collection(id: PlaylistId): Outcome<PlaylistDetail> = fromCatalogue {
        val key = id.providerKey
        if (key.startsWith("MPRE")) {
            val album = YouTube.album(key).getOrThrow()
            PlaylistDetail(requireNotNull(album.album.collection()), filtered(album.songs).tracks())
        } else {
            val playlist = YouTube.playlist(key.removePrefix("VL")).getOrThrow()
            PlaylistDetail(playlist.playlist.summary(), filtered(playlist.songs).tracks())
        }
    }

    override val likedIds = favorites.favorites
    override val likedTracks = favorites.tracks.map { tracks -> tracks.filter { it.id.sourceId == OpusCatalogueSource } }
    override fun setLiked(track: Track, liked: Boolean) = favorites.setLiked(track.id, liked)

    override val playlists = localPlaylists.playlists.map { rows ->
        rows.orEmpty().filter { it.editable }.map { OnlinePlaylist(it.id, it.name, it.trackCount, it.coverKey) }
    }
    override fun playlist(id: String) = localPlaylists.playlist(id).map { detail ->
        detail?.let {
            OnlinePlaylistContents(
                OnlinePlaylist(it.playlist.id, it.playlist.name, it.playlist.trackCount, it.playlist.coverKey),
                it.entries.map { OnlinePlaylistEntry(it.entryId, it.track) },
            )
        }
    }

    override suspend fun createPlaylist(name: String, tracks: List<Track>, coverKey: String?) =
        localPlaylists.create(name, tracks.map { it.id }, coverKey)

    override fun renamePlaylist(id: String, name: String, coverKey: String?) = localPlaylists.rename(id, name, coverKey)
    override fun deletePlaylist(id: String) = localPlaylists.delete(id)
    override fun addToPlaylist(id: String, tracks: List<Track>, onAdded: (Int) -> Unit) =
        localPlaylists.add(id, tracks.map { it.id }, onAdded)
    override suspend fun playlistsHoldingAll(tracks: List<Track>) = localPlaylists.playlistsHoldingAll(tracks.map { it.id })
    override fun removeFromPlaylist(id: String, entryId: Long) = localPlaylists.remove(id, entryId)
    override fun movePlaylistEntry(id: String, entryId: Long, toIndex: Int) = localPlaylists.move(id, entryId, toIndex)

    override val recentlyPlayed = database.recentEvents(80).map { events ->
        events.map { catalog.remember(it.song.toMediaMetadata()) }.filter { it.id.sourceId == OpusCatalogueSource }.distinctBy { it.id }
    }
    override fun clearHistory() {
        scope.launch(Dispatchers.IO) {
            database.withTransaction {
                events().first().filterNot { it.song.song.isLocal }.forEach { delete(it.event) }
            }
        }
    }

    override suspend fun libraryPlaylists(offset: Int, limit: Int): Outcome<List<PlaylistSummary>> =
        fromCatalogue { library("FEmusic_liked_playlists").filterIsInstance<PlaylistItem>().drop(offset).take(limit).map { it.summary() } }

    override suspend fun libraryAlbums(offset: Int, limit: Int): Outcome<List<AlbumSummary>> =
        fromCatalogue { library("FEmusic_liked_albums").filterIsInstance<AlbumItem>().drop(offset).take(limit).map { it.summary() } }

    override suspend fun libraryArtists(offset: Int, limit: Int): Outcome<List<ArtistSummary>> =
        fromCatalogue { library("FEmusic_library_corpus_artists").filterIsInstance<ArtistItem>().drop(offset).take(limit).map { it.summary() } }

    override suspend fun accountHistory(offset: Int, limit: Int): Outcome<List<HistoryEntry>> =
        Outcome.Success(recentlyPlayed.first().drop(offset).take(limit).map { HistoryEntry(it, null) })

    private suspend fun library(key: String) = filtered(YouTube.library(key).getOrThrow().items)

    private suspend fun <T> fromCatalogue(block: suspend () -> T): Outcome<T> {
        if (OfflineMode.isOn) return Outcome.Failure(PodiumError.Network())
        return try {
            Outcome.Success(withContext(Dispatchers.IO) { block() })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Outcome.Failure(PodiumError.Network(e.localizedMessage))
        }
    }

    private suspend fun <T : YTItem> filtered(items: List<T>): List<T> {
        val hideExplicit = context.dataStore.data.first()[HideExplicitKey] == true
        return if (hideExplicit) items.filterNot { it.explicit } else items
    }

    private fun List<YTItem>.tracks() = filterIsInstance<SongItem>().map { catalog.remember(it.toMediaMetadata()) }
    private fun ArtistItem.summary() = ArtistSummary(ArtistId.of(OpusCatalogueSource, id), title, thumbnail?.let { ArtworkRef(OpusCatalogueSource, it) })
    private fun AlbumItem.summary() = AlbumSummary(AlbumId.of(OpusCatalogueSource, browseId), title, artists.orEmpty().joinToString { it.name }, ArtworkRef(OpusCatalogueSource, thumbnail), year)
    private fun PlaylistItem.summary() = PlaylistSummary(PlaylistId.of(OpusCatalogueSource, id), title, author?.name.orEmpty(), thumbnail?.let { ArtworkRef(OpusCatalogueSource, it) })
    private fun YTItem.collection(): PlaylistSummary? = when (this) {
        is PlaylistItem -> summary()
        is AlbumItem -> PlaylistSummary(PlaylistId.of(OpusCatalogueSource, browseId), title, artists.orEmpty().joinToString { it.name }, ArtworkRef(OpusCatalogueSource, thumbnail), isAlbum = true, year = year)
        else -> null
    }
}
