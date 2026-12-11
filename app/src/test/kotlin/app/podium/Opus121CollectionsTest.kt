package app.podium

import androidx.compose.runtime.mutableStateListOf
import app.podium.core.model.SourceId
import app.podium.core.model.SourceRef
import app.podium.core.model.Track
import app.podium.core.model.TrackId
import app.podium.feature.library.LibraryState
import app.podium.feature.library.VintageSelectionResume
import com.mochyy.mochymusic.db.matchesCollectionQuery
import com.mochyy.mochymusic.ui.component.detail.CollectionMarks
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Opus121CollectionsTest {
    @Test
    fun restoresBothMarkedEntriesAfterSelectAllAndManualChanges() {
        val original = CollectionMarks(selected = setOf(101, 103))
        val all = original.selectAllOrRestore(listOf(101, 102, 103))
        assertEquals(setOf(101, 102, 103), all.selected)
        assertEquals(setOf(101, 103), all.previous)
        val restored = all.toggle(101).selectAllOrRestore(listOf(103, 101, 102))
        assertEquals(original, restored)
        assertEquals(all, restored.selectAllOrRestore(listOf(101, 102, 103)))
    }

    @Test
    fun emptySnapshotIsRestoredEvenIfNewEntriesAreAdded() {
        val all = CollectionMarks<Int>().selectAllOrRestore(listOf(101, 102))
        assertEquals(emptySet<Int>(), all.previous)
        val restored = all.selectAllOrRestore(listOf(101, 102, 103))
        assertTrue(restored.selected.isEmpty())
        assertNull(restored.previous)
    }

    @Test
    fun deletedEntryIsPrunedFromSnapshotWithoutSelectingADuplicate() {
        // 10 and 20 are different playlist entries that can point to the same recording.
        val all = CollectionMarks(selected = setOf(10, 30)).selectAllOrRestore(listOf(10, 20, 30))
        val restored = all.keep(setOf(20, 30)).selectAllOrRestore(listOf(30, 20))
        assertEquals(setOf(30), restored.selected)
    }

    @Test
    fun favoriteDateOrderInterleavesSourcesAndKeepsDeviceFolderFiltering() = runBlocking {
        val localSource = SourceId("local")
        val onlineSource = SourceId("online")
        fun track(source: SourceId, key: String) =
            Track(TrackId.of(source, key), SourceRef(source, key), key, emptyList())
        val hidden = track(localSource, "hidden")
        val a = track(localSource, "A")
        val b = track(onlineSource, "B")
        val c = track(localSource, "C")
        val undated = track(onlineSource, "undated")
        val collection = favoriteCollections(
            flowOf("account"), flowOf(LibraryState.Ready(listOf(a, c))),
            flowOf(listOf(undated, a, hidden, b, c)),
            isLocal = { it.sourceId == localSource }, isOnline = { it.sourceId == onlineSource },
        ).first()
        assertEquals(listOf(c, b, a, undated), collection.tracks)
        assertEquals("account", collection.account)
        assertFalse(collection.loading)
    }

    @Test
    fun favoriteSearchMatchesExistingModernCriteria() {
        val artists = sequenceOf("Pereira", "Las Panteras")
        assertTrue(matchesCollectionQuery("", "La Pantera", artists))
        assertTrue(matchesCollectionQuery("PANTERA", "La Pantera", artists))
        assertTrue(matchesCollectionQuery("reira", "La Pantera", artists))
        assertFalse(matchesCollectionQuery("another song", "La Pantera", artists))
    }

    @Test
    fun cancelingVintagePlaylistCreationReturnsMarksAndSearchToTheSameAccount() {
        val navigator = Navigator(mutableStateListOf(Dest.Home, Dest.Favorites))
        val tracks = listOf(TrackId.of(SourceId("local"), "picked"))
        val selection = VintageSelectionResume(setOf(tracks.single().value), "picked")
        navigator.createPlaylistFromSelection(tracks, selection, "account")
        assertEquals(Dest.SelectionPlaylist, navigator.current)
        assertEquals(tracks, navigator.playlistSelectionTracks())

        assertTrue(navigator.pop())
        assertEquals(Dest.Favorites, navigator.current)
        assertEquals(selection, navigator.selectionToRestore(Dest.Favorites, "account"))
        assertNull(navigator.selectionToRestore(Dest.Favorites, "other"))
        assertNull(navigator.selectionToRestore(Dest.Playlist("list", "Test"), "account"))
        navigator.clearSelectionToRestore()
        assertNull(navigator.selectionToRestore(Dest.Favorites, "account"))
    }

    @Test
    fun completingVintagePlaylistCreationDoesNotRestoreSelection() {
        val playlist = Dest.Playlist("list", "Test")
        val navigator = Navigator(mutableStateListOf(Dest.Home, playlist))
        val track = TrackId.of(SourceId("local"), "picked")
        navigator.createPlaylistFromSelection(listOf(track), VintageSelectionResume(setOf("103")))
        navigator.completePlaylistSelection()
        assertEquals(playlist, navigator.current)
        assertNull(navigator.selectionToRestore(playlist))
    }
}
