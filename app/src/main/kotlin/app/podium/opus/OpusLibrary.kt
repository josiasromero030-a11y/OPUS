package app.podium.opus

import app.podium.core.model.AlbumId
import app.podium.core.model.ArtistId
import app.podium.core.model.LibraryGrouping
import app.podium.core.model.PlaylistCovers
import app.podium.core.model.SourceId
import app.podium.core.model.Track
import app.podium.core.model.TrackId
import app.podium.feature.library.AlbumDetail
import app.podium.feature.library.ArtistDetail
import app.podium.feature.library.LibraryAlbum
import app.podium.feature.library.LibraryArtist
import app.podium.feature.library.LibraryIndex
import app.podium.feature.library.LibraryPlaylist
import app.podium.feature.library.LibraryPlaylistEntry
import app.podium.feature.library.LibraryRepository
import app.podium.feature.library.LibraryState
import app.podium.feature.library.PlaylistDetail
import app.podium.feature.library.PlaylistRepository
import app.podium.feature.library.SourceAction
import app.podium.player.api.FavoritesRepository
import com.mochyy.mochymusic.db.MusicDatabase
import com.mochyy.mochymusic.db.insertSelectedTracks
import com.mochyy.mochymusic.db.entities.Album
import com.mochyy.mochymusic.db.entities.Artist
import com.mochyy.mochymusic.db.entities.Playlist
import com.mochyy.mochymusic.db.entities.PlaylistEntity
import com.mochyy.mochymusic.db.entities.PlaylistSongMap
import com.mochyy.mochymusic.models.toMediaMetadata
import com.mochyy.mochymusic.playback.PlayerConnection
import com.mochyy.mochymusic.utils.SyncUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class OpusLocalLibrary(
    private val database: MusicDatabase,
    scope: CoroutineScope,
    private val index: OpusTrackIndex,
    folders: OpusFolders,
) : LibraryRepository {
    override val pendingActions = MutableStateFlow<List<SourceAction>>(emptyList())
    override val songs = combine(
        database.songsByCreateDateAsc(),
        database.localSongsByCreateDateAsc(),
        folders.paths,
        folders.selection,
    ) { saved, local, paths, selection ->
        LibraryState.Ready((local + saved).distinctBy { it.id }
            .filter { !it.song.isLocal || paths[it.id]?.let(selection::includes) != false }
            .map { song -> index.remember(song.toMediaMetadata()) })
    }.flowOn(Dispatchers.Default).stateIn<LibraryState>(scope, SharingStarted.WhileSubscribed(5_000), LibraryState.Loading)

    override fun albums() = database.albumsLikedByNameAsc().map { albums ->
        albums.map { it.toVintageAlbum() }.sortedBy { LibraryGrouping.sortKey(it.title) }
    }.flowOn(Dispatchers.Default)

    override fun album(id: AlbumId) = id.value.substringAfter('|').let { key ->
        combine(database.albumWithSongs(key), database.librarySongsWithAlbum(key)) { details, related ->
            val tracks = (details?.songs.orEmpty() + related).distinctBy { it.id }
                .map { index.remember(it.toMediaMetadata()) }
            if (details == null) {
                LibraryIndex.album(tracks, id)
            } else {
                AlbumDetail(Album(details.album, details.artists).toVintageAlbum().copy(id = id), tracks)
            }
        }.flowOn(Dispatchers.Default)
    }

    override fun artists() = database.artistsBookmarkedByNameAsc().map { artists ->
        artists.map { it.toVintageArtist() }.sortedBy { LibraryGrouping.sortKey(it.name) }
    }.flowOn(Dispatchers.Default)

    override fun artist(id: ArtistId) = id.value.substringAfter('|').let { key ->
        combine(database.artist(key), database.artistSongsByNameAsc(key)) { artist, songs ->
            val tracks = songs.map { index.remember(it.toMediaMetadata()) }
            artist?.let {
                val albums = LibraryIndex.albums(tracks)
                val summary = it.toVintageArtist().copy(
                    id = id,
                    albumCount = albums.size,
                    covers = albums.mapNotNull(LibraryAlbum::artworkUri).distinct().take(6),
                )
                ArtistDetail(summary, albums, tracks)
            }
        }.flowOn(Dispatchers.Default)
    }
}

private fun collectionSource(local: Boolean): SourceId = if (local) OpusLocal else OpusCatalogueSource

private fun Album.toVintageAlbum() = LibraryAlbum(
    id = AlbumId.of(collectionSource(album.isLocal), id),
    title = title,
    artist = artists.joinToString { it.name },
    artistId = ArtistId.of(collectionSource(artists.firstOrNull()?.isLocal == true), artists.firstOrNull()?.id.orEmpty()),
    artworkUri = thumbnailUrl,
    year = album.year,
    trackCount = album.songCount,
)

private fun Artist.toVintageArtist() = LibraryArtist(
    id = ArtistId.of(collectionSource(artist.isLocal), id),
    name = title,
    artworkUri = thumbnailUrl,
    albumCount = 0,
    trackCount = songCount,
    covers = emptyList(),
)

internal class OpusFavorites(
    private val database: MusicDatabase,
    private val scope: CoroutineScope,
    private val index: OpusTrackIndex,
    private val connection: PlayerConnection,
    private val sync: SyncUtils,
) : FavoritesRepository {
    val tracks = database.likedSongsByCreateDateAsc().map { it.map { song -> index.remember(song.toMediaMetadata()) } }
    override val favorites = tracks.map { tracks -> tracks.mapTo(mutableSetOf()) { it.id } }
        .flowOn(Dispatchers.Default)
        .stateIn<Set<TrackId>>(scope, SharingStarted.WhileSubscribed(5_000), emptySet())

    override fun toggle(id: TrackId) {
        if (connection.mediaMetadata.value?.id == id.opusId) connection.toggleLike()
        else changeLiked(id) { !it }
    }

    fun setLiked(id: TrackId, liked: Boolean) {
        if (connection.mediaMetadata.value?.id == id.opusId) connection.service.setLiked(liked)
        else changeLiked(id) { liked }
    }

    private fun changeLiked(id: TrackId, target: (Boolean) -> Boolean) {
        scope.launch(Dispatchers.IO) {
            database.withTransaction {
                val existing = getSongById(id.opusId)?.song
                val liked = target(existing?.liked == true)
                if (existing == null) {
                    val metadata = index.metadata(id) ?: return@withTransaction
                    if (!liked) return@withTransaction
                    insert(metadata) { it.localToggleLike() }
                    getSongById(id.opusId)?.song?.let(sync::likeSong)
                } else if (existing.liked != liked) {
                    val updated = existing.toggleLike()
                    update(updated)
                    sync.likeSong(updated)
                }
            }
        }
    }
}

private const val CoverPath = "file:///android_asset/playlist_covers/"
private fun Playlist.toVintagePlaylist() = LibraryPlaylist(
    id = id,
    name = playlist.name,
    trackCount = songCount,
    covers = thumbnails,
    editable = playlist.isEditable && playlist.browseId == null,
    coverKey = playlist.thumbnailUrl?.takeIf { it.startsWith(CoverPath) }?.removePrefix(CoverPath)?.removeSuffix(".jpg"),
)

internal class OpusPlaylists(
    private val database: MusicDatabase,
    private val scope: CoroutineScope,
    private val index: OpusTrackIndex,
) : PlaylistRepository {
    override val playlists = combine(database.playlistsByCreateDateAsc(), database.importedPlaylists()) { rows, imported ->
        val importedIds = imported.mapTo(hashSetOf()) { it.playlistId }
        rows.filter { it.id in importedIds || (it.playlist.browseId == null && it.playlist.isEditable) }
            .map { it.toVintagePlaylist() }
    }
        .flowOn(Dispatchers.Default)
        .stateIn<List<LibraryPlaylist>?>(scope, SharingStarted.WhileSubscribed(5_000), null)

    override fun playlist(id: String) = combine(database.playlist(id), database.playlistSongs(id)) { playlist, songs ->
        playlist?.let { row ->
            PlaylistDetail(
                row.toVintagePlaylist(),
                songs.map { LibraryPlaylistEntry(it.map.id.toLong(), index.remember(it.song.toMediaMetadata())) },
            )
        }
    }

    override suspend fun create(name: String, songs: List<TrackId>, coverKey: String?): String {
        val entry = PlaylistEntity(name = name, isLocal = true, thumbnailUrl = coverUri(coverKey))
        withContext(Dispatchers.IO) {
            database.withTransaction {
                insert(entry)
                addTracks(entry.id, songs, emptySet(), 0)
            }
        }
        return entry.id
    }

    override suspend fun createSelection(name: String, songs: List<TrackId>, coverKey: String?): String {
        require(songs.isNotEmpty())
        val entry = PlaylistEntity(name = name, isLocal = true, thumbnailUrl = coverUri(coverKey))
        database.withTransaction {
            insert(entry)
            insertSelectedTracks(entry.id, songs.map { it.opusId })
        }
        return entry.id
    }

    override fun rename(id: String, name: String, coverKey: String?) {
        scope.launch(Dispatchers.IO) {
            database.withTransaction {
                val entry = playlistEntity(id)?.takeIf { it.isEditable && it.browseId == null } ?: return@withTransaction
                update(entry.copy(name = name, thumbnailUrl = coverUri(coverKey) ?: entry.thumbnailUrl))
            }
        }
    }

    override fun delete(id: String) {
        scope.launch(Dispatchers.IO) {
            database.withTransaction {
                playlistEntity(id)?.takeIf { it.isEditable && it.browseId == null }?.let { delete(it) }
            }
        }
    }

    override fun add(id: String, songs: List<TrackId>, onAdded: (Int) -> Unit) {
        scope.launch {
            var added = 0
            withContext(Dispatchers.IO) {
                database.withTransaction {
                    if (playlistEntity(id)?.let { it.isEditable && it.browseId == null } != true) return@withTransaction
                    val existing = playlistSongs(id).first()
                    added = addTracks(id, songs, existing.mapTo(mutableSetOf()) { it.map.songId }, existing.size)
                }
            }
            onAdded(added)
        }
    }

    override suspend fun playlistsHoldingAll(songs: List<TrackId>): Set<String> =
        database.playlistIdsContainingSongs(songs.map { it.opusId }.distinct()).toSet()

    override fun remove(id: String, entryId: Long) {
        scope.launch(Dispatchers.IO) {
            database.withTransaction {
                if (playlistEntity(id)?.let { it.isEditable && it.browseId == null } != true) return@withTransaction
                val entries = playlistSongs(id).first()
                val row = entries.firstOrNull { it.map.id.toLong() == entryId } ?: return@withTransaction
                move(id, row.map.position, entries.lastIndex)
                delete(row.map)
            }
        }
    }

    override fun move(id: String, entryId: Long, toIndex: Int) {
        scope.launch(Dispatchers.IO) {
            database.withTransaction {
                if (playlistEntity(id)?.let { it.isEditable && it.browseId == null } != true) return@withTransaction
                val entries = playlistSongs(id).first()
                val row = entries.firstOrNull { it.map.id.toLong() == entryId } ?: return@withTransaction
                move(id, row.map.position, toIndex.coerceIn(entries.indices))
            }
        }
    }

    private suspend fun MusicDatabase.addTracks(
        id: String, songs: List<TrackId>, existing: Set<String>, start: Int,
    ): Int {
        var position = start
        songs.distinct().filter { it.opusId !in existing }.forEach { track ->
            val metadata = index.metadata(track)
            if (metadata != null) insert(metadata)
            if (getSongById(track.opusId) != null) insert(PlaylistSongMap(playlistId = id, songId = track.opusId, position = position++))
        }
        return position - start
    }

    private fun coverUri(key: String?): String? = key?.takeIf { it in PlaylistCovers.keys }?.let { "$CoverPath$it.jpg" }
}
