package com.mochyy.mochymusic.db

import com.mochyy.mochymusic.db.entities.PlaylistSongMap
import com.mochyy.mochymusic.db.entities.SongEntity
import com.mochyy.mochymusic.utils.SyncUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** The two interfaces edit the same collection rows, even when a track appears twice. */
internal class CollectionSelection(private val database: MusicDatabase, private val sync: SyncUtils) {
    suspend fun removeFromPlaylist(playlistId: String, entryIds: Set<Long>): Int {
        if (entryIds.isEmpty()) return 0
        var removed = 0
        database.withTransaction {
            check(playlistEntity(playlistId)?.let { it.isEditable && it.browseId == null } == true)
            val entries = playlistSongs(playlistId).first()
            var last = entries.maxOfOrNull { it.map.position } ?: return@withTransaction
            for (entry in entries.asReversed()) {
                val row = entry.map
                if (row.id.toLong() !in entryIds) continue
                move(playlistId, row.position, last)
                delete(row)
                last--
                removed++
            }
        }
        return removed
    }

    suspend fun removeLikes(songIds: List<String>): Int = withContext(Dispatchers.IO) {
        val updated = mutableListOf<SongEntity>()
        database.withTransaction {
            for (id in songIds.distinct()) {
                val song = getSongById(id)?.song ?: continue
                if (!song.liked) continue
                val unliked = song.toggleLike()
                update(unliked)
                updated += unliked
            }
        }
        updated.forEach(sync::likeSong)
        updated.size
    }

    suspend fun copyTo(playlistId: String, songIds: List<String>): Int {
        var added = 0
        database.withTransaction { added = insertSelectedTracks(playlistId, songIds) }
        return added
    }
}

/** Call inside the transaction that creates or adds to an owned playlist. */
internal suspend fun MusicDatabase.insertSelectedTracks(playlistId: String, songIds: List<String>): Int {
    check(playlistEntity(playlistId)?.let { it.isEditable && it.browseId == null } == true)
    val entries = playlistSongs(playlistId).first()
    val existing = entries.mapTo(HashSet()) { it.map.songId }
    val added = songIds.distinct().filterNot { it in existing }
    check(added.all { getSongById(it) != null })
    var position = (entries.maxOfOrNull { it.map.position } ?: -1) + 1
    added.forEach { id -> insert(PlaylistSongMap(playlistId = playlistId, songId = id, position = position++)) }
    return added.size
}

internal fun matchesCollectionQuery(query: String, title: String, artistNames: Sequence<String>): Boolean =
    query.isEmpty() || title.contains(query, ignoreCase = true) || artistNames.any { it.contains(query, ignoreCase = true) }
