package com.mochyy.mochymusic.db

import com.mochyy.mochymusic.db.entities.SongEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class IndependentFavoritesTest {
    private val track = SongEntity(id = "test-track", title = "Test track", albumId = "test-album")
    private val savedAt = LocalDateTime.of(2025, 1, 2, 3, 4)

    @Test
    fun songLikeDoesNotChangeLibraryOrAlbum() {
        val liked = track.toggleLike()

        assertTrue(liked.liked)
        assertNotNull(liked.likedDate)
        assertNull(liked.inLibrary)
        assertFalse(liked.addedByLike)
        assertEquals(track.albumId, liked.albumId)
        assertEquals(track, liked.toggleLike())
    }

    @Test
    fun songLikePreservesExplicitAndHistoricalLibraryEntries() {
        for (historical in listOf(false, true)) {
            val existing = track.copy(inLibrary = savedAt, addedByLike = historical)
            val liked = existing.toggleLike()

            assertEquals(savedAt, liked.inLibrary)
            assertEquals(historical, liked.addedByLike)
            assertEquals(existing, liked.toggleLike())
        }
    }

    @Test
    fun removingSongFromLibraryPreservesItsLike() {
        val liked = track.toggleLike()
        val saved = liked.toggleLibrary(syncToYouTube = false)

        assertNotNull(saved.inLibrary)
        assertEquals(liked, saved.toggleLibrary(syncToYouTube = false))
    }
}
