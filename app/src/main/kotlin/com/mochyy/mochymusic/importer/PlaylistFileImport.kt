package com.mochyy.mochymusic.importer

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.mochyy.mochymusic.db.MusicDatabase
import com.mochyy.mochymusic.db.entities.ArtistEntity
import com.mochyy.mochymusic.db.entities.ImportSession
import com.mochyy.mochymusic.db.entities.ImportSessionSong
import com.mochyy.mochymusic.db.entities.ImportedPlaylist
import com.mochyy.mochymusic.db.entities.ImportedSong
import com.mochyy.mochymusic.db.entities.PlaylistEntity
import com.mochyy.mochymusic.db.entities.PlaylistSongMap
import com.mochyy.mochymusic.db.entities.SongArtistMap
import com.mochyy.mochymusic.db.entities.SongEntity
import com.mochyy.mochymusic.models.toMediaMetadata
import com.mochyy.mochymusic.utils.OfflineMode
import com.music.innertube.YouTube
import com.music.innertube.models.SongItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDateTime
import java.util.UUID

internal sealed interface FilePlaylistSong {
    val id: String
    data class Existing(override val id: String) : FilePlaylistSong
    data class Online(val item: SongItem) : FilePlaylistSong {
        override val id get() = item.id
    }
    data class Local(val uri: Uri, val metadata: LocalAudioMetadata) : FilePlaylistSong {
        override val id = "LOCAL_${UUID.nameUUIDFromBytes(uri.toString().toByteArray())}"
    }
}

internal data class FilePlaylistReview(
    val name: String,
    val songs: List<FilePlaylistSong>,
    val skipped: List<FilePlaylistEntry>,
    val duplicates: Int,
)

internal class PlaylistFileImport(private val context: Context, private val database: MusicDatabase) {
    private val resolver get() = context.contentResolver

    suspend fun read(uri: Uri, format: PlaylistFileFormat, progress: (Int, Int) -> Unit): FilePlaylistReview =
        withContext(Dispatchers.IO) {
            val fileName = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null }
                ?: uri.lastPathSegment?.substringAfterLast('/')
                ?: throw InvalidPlaylistFile()
            if (!fileName.endsWith(".${format.extension}", ignoreCase = true)) throw InvalidPlaylistFile()
            val entries = resolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)
                ?.use { readPlaylistFile(it, format) } ?: throw InvalidPlaylistFile()
            if (entries.isEmpty()) throw InvalidPlaylistFile()

            val local = database.localSongsByCreateDateAsc().first()
            val byUri = local.mapNotNull { song -> song.song.localUri?.let { it to song.id } }.toMap()
            val byPath = byUri.entries.groupBy { storagePath(it.key) }
            val fileDirectory = storagePath(uri.toString())?.let { it.substringBeforeLast('/', it.substringBefore(':') + ":") }
            val granted = resolver.persistedUriPermissions.filter { it.isReadPermission }
                .mapNotNull { permission ->
                    val root = storagePath(permission.uri.toString()) ?: return@mapNotNull null
                    root to permission.uri
                }

            val cache = HashMap<List<String?>, FilePlaylistSong?>()
            val found = LinkedHashMap<String, FilePlaylistSong>()
            val skipped = mutableListOf<FilePlaylistEntry>()
            var duplicates = 0
            progress(0, entries.size)
            for ((index, entry) in entries.withIndex()) {
                ensureActive()
                val key = listOf(entry.reference, entry.title, entry.artist, entry.album)
                val song = if (entry.usable) cache.getOrPut(key) {
                    withTimeoutOrNull(12_000) {
                        checkedLookup { resolve(entry, byUri, byPath, fileDirectory, granted) }
                    }
                } else null
                when {
                    song == null -> skipped += entry
                    found.putIfAbsent(song.id, song) != null -> duplicates++
                }
                progress(index + 1, entries.size)
            }
            FilePlaylistReview(fileName.dropLast(format.extension.length + 1), found.values.toList(), skipped, duplicates)
        }

    private suspend fun resolve(
        entry: FilePlaylistEntry,
        byUri: Map<String, String>,
        byPath: Map<String?, List<Map.Entry<String, String>>>,
        fileDirectory: String?,
        granted: List<Pair<String, Uri>>,
    ): FilePlaylistSong? {
        val ref = entry.reference
        val videoId = ref?.let(::playlistFileVideoId)
        if (videoId != null) {
            database.getSongById(videoId)?.let { return FilePlaylistSong.Existing(it.id) }
            if (OfflineMode.isOn) return null
            return checkedLookup { YouTube.queue(videoIds = listOf(videoId)).getOrThrow() }
                ?.singleOrNull { it.id == videoId }?.let(FilePlaylistSong::Online)
        }
        if (ref != null) {
            byUri[ref]?.let { id -> return if (readable(Uri.parse(ref))) FilePlaylistSong.Existing(id) else null }
            val path = storagePath(ref, fileDirectory) ?: return null
            val indexed = byPath[path].orEmpty()
            if (indexed.isNotEmpty()) {
                val existing = indexed.singleOrNull() ?: return null
                return if (readable(Uri.parse(existing.key))) FilePlaylistSong.Existing(existing.value) else null
            }
            // Only use an existing Storage Access Framework grant for this exact document.
            val allowed = granted.filter { (root, _) ->
                path == root || path.startsWith(if (root.endsWith(':')) root else "$root/")
            }
            val audio = allowed.firstNotNullOfOrNull { (_, permission) ->
                val document = if (DocumentsContract.isTreeUri(permission)) {
                    DocumentsContract.buildDocumentUriUsingTree(permission, path)
                } else permission.takeIf { storagePath(it.toString()) == path }
                document?.takeIf { readable(it) && resolver.getType(it)?.startsWith("audio/") == true }
            } ?: return null
            val metadata = extractAudioMetadata(context, audio)
            return metadata.takeIf { it.durationSeconds > 0 }?.let { FilePlaylistSong.Local(audio, it) }
        }
        val title = entry.title ?: return null
        val artist = entry.artist ?: return null
        fun matches(name: String, artists: List<String>, album: String?): Boolean =
            name.trim().equals(title, ignoreCase = true) &&
                artists.any { it.trim().equals(artist, ignoreCase = true) } &&
                (entry.album == null || entry.album.equals(album?.trim(), ignoreCase = true))

        val saved = database.searchSongs(title).first().filter {
            matches(it.song.title, it.artists.map { credit -> credit.name }, it.album?.title ?: it.song.albumName) &&
                (!it.song.isLocal || it.song.localUri?.let { uri -> readable(Uri.parse(uri)) } == true)
        }
        if (saved.isNotEmpty()) return saved.singleOrNull()?.let { FilePlaylistSong.Existing(it.id) }
        if (OfflineMode.isOn) return null
        val results = checkedLookup { YouTube.search("$title $artist", YouTube.SearchFilter.FILTER_SONG).getOrThrow() }
            ?: return null
        return results.items.filterIsInstance<SongItem>().distinctBy { it.id }
            .singleOrNull { matches(it.title, it.artists.map { credit -> credit.name }, it.album?.name) }
            ?.let(FilePlaylistSong::Online)
    }

    private fun readable(uri: Uri): Boolean = uri.scheme == "content" &&
        runCatching { resolver.openAssetFileDescriptor(uri, "r")?.use { it.fileDescriptor.valid() } == true }.getOrDefault(false)

    suspend fun save(name: String, songs: List<FilePlaylistSong>): Int {
        var added = 0
        database.withTransaction {
            val now = LocalDateTime.now()
            val source = ImportSource.OTHER.key
            val playlist = PlaylistEntity(name = name, bookmarkedAt = now, isEditable = true)
            val existing = songs.mapNotNull { song ->
                val current = getSongByIdBlocking(song.id)?.song
                when {
                    current != null && (!current.isLocal || current.localUri?.let { readable(Uri.parse(it)) } == true) -> song to current
                    current != null || song is FilePlaylistSong.Existing -> null
                    song is FilePlaylistSong.Local && !readable(song.uri) -> null
                    else -> song to null
                }
            }
            if (existing.isEmpty()) return@withTransaction

            val session = insert(ImportSession(source = source, startedAt = now))
            insert(playlist)
            insert(ImportedPlaylist(playlist.id, source, session, now))
            existing.forEachIndexed { position, (song, current) ->
                when {
                    current != null -> if (current.inLibrary == null || current.addedByLike) {
                        update(current.copy(inLibrary = current.inLibrary ?: now, addedByLike = false))
                    }
                    song is FilePlaylistSong.Online -> insert(song.item.toMediaMetadata()) { it.copy(inLibrary = now) }
                    song is FilePlaylistSong.Local -> {
                        val tags = song.metadata
                        insert(SongEntity(
                            id = song.id, title = tags.title, duration = tags.durationSeconds, albumName = tags.album,
                            isLocal = true, inLibrary = now, localUri = song.uri.toString(), genre = tags.genre.orEmpty(),
                        ))
                        val artistId = artistByName(tags.artist)?.id ?: ArtistEntity.generateArtistId().also {
                            insert(ArtistEntity(id = it, name = tags.artist, isLocal = true))
                        }
                        insert(SongArtistMap(songId = song.id, artistId = artistId, position = 0))
                    }
                }
                insert(ImportedSong(songId = song.id, source = source, importedAt = now))
                insert(ImportSessionSong(session, song.id, addedToLibrary = current?.inLibrary == null, liked = false))
                insert(PlaylistSongMap(playlistId = playlist.id, songId = song.id, position = position))
            }
            added = existing.size
        }
        return added
    }
}

private const val ExternalStorageProvider = "com.android.externalstorage.documents"

/** Canonical external-storage document identity. Do not open paths directly. */
internal fun storagePath(reference: String, directory: String? = null): String? {
    val uri = Uri.parse(reference)
    val path = when {
        uri.scheme == "content" && uri.authority == ExternalStorageProvider ->
            runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull()
                ?: runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull()
        uri.scheme == "content" && uri.authority == "com.android.providers.downloads.documents" ->
            runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull()
                ?.takeIf { it.startsWith("raw:") }?.removePrefix("raw:")?.let(::absoluteStoragePath)
        uri.scheme == "file" && uri.authority.isNullOrEmpty() -> absoluteStoragePath(uri.path.orEmpty())
        uri.scheme == null && reference.startsWith('/') -> absoluteStoragePath(reference)
        uri.scheme == null && directory != null -> "$directory/$reference"
        else -> null
    } ?: return null
    val volume = path.substringBefore(':')
    if (volume.isBlank() || ':' !in path) return null
    val parts = mutableListOf<String>()
    for (part in path.substringAfter(':').split('/')) when (part) {
        "", "." -> Unit
        ".." -> if (parts.isEmpty()) return null else parts.removeAt(parts.lastIndex)
        else -> parts += part
    }
    return "$volume:${parts.joinToString("/")}"
}

private fun absoluteStoragePath(path: String): String? = when {
    path.startsWith("/storage/emulated/0/") -> "primary:${path.removePrefix("/storage/emulated/0/")}"
    path.startsWith("/sdcard/") -> "primary:${path.removePrefix("/sdcard/")}"
    path.startsWith("/storage/") && path.removePrefix("/storage/").substringBefore('/').matches(Regex("[A-Fa-f0-9]{4}-[A-Fa-f0-9]{4}")) ->
        path.removePrefix("/storage/").replaceFirst('/', ':')
    else -> null
}

private suspend fun <T> checkedLookup(block: suspend () -> T): T? = try {
    block()
} catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    null
}
