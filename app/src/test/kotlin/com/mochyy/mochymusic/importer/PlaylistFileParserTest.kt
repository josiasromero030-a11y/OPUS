package com.mochyy.mochymusic.importer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class PlaylistFileParserTest {
    @Test
    fun csvReadsQuotedCommasEscapedQuotesBomAndMixedLineEndings() {
        val csv = "\uFEFFTítulo,Artista,Álbum,URL\r\n\"One, two\",Alice,\"The \"\"Album\"\"\",\n\"Line\r\ntwo\",Bob,,\nNo artist,,,\n"
        val rows = readPlaylistFile(csv.reader(), PlaylistFileFormat.CSV)

        assertEquals(listOf("One, two", "Line\r\ntwo", "No artist"), rows.map { it.title })
        assertEquals("The \"Album\"", rows.first().album)
        assertFalse(rows.last().usable)
    }

    @Test
    fun csvAcceptsIdWithoutMetadataButRejectsInsufficientHeadersAndBrokenQuoting() {
        val rows = readPlaylistFile("YouTube ID;Track\nv1x2Y3Z4_56;".reader(), PlaylistFileFormat.CSV)
        assertEquals("v1x2Y3Z4_56", rows.single().reference)
        assertThrows(InvalidPlaylistFile::class.java) {
            readPlaylistFile("Title,Album\nExample,Album".reader(), PlaylistFileFormat.CSV)
        }
        assertThrows(InvalidPlaylistFile::class.java) {
            readPlaylistFile("Title,Artist\n\"Example,Artist".reader(), PlaylistFileFormat.CSV)
        }
    }

    @Test
    fun m3uPreservesOrderAndOnlyUsesExtinfForTheNextEntry() {
        val m3u = "\uFEFF#EXTM3U\r\n# Comment\r\n#EXTINF:173,Alice - First, again\r\n" +
            "../Music/sample.flac\r\n#another comment\r\nhttps://youtu.be/v1x2Y3Z4_56"
        val rows = readPlaylistFile(m3u.reader(), PlaylistFileFormat.M3U)

        assertEquals(listOf("../Music/sample.flac", "https://youtu.be/v1x2Y3Z4_56"), rows.map { it.reference })
        assertEquals(listOf(4, 6), rows.map { it.number })
        assertEquals("First, again", rows.first().title)
        assertEquals("Alice", rows.first().artist)
        assertNull(rows.last().title)
    }

    @Test
    fun m3uHandlesEmptyPlaylistsAndRejectsHlsAndBinaryFiles() {
        assertEquals(emptyList<FilePlaylistEntry>(), readPlaylistFile("#EXTM3U\n# comment".reader(), PlaylistFileFormat.M3U))
        assertThrows(InvalidPlaylistFile::class.java) {
            readPlaylistFile("#EXTM3U\n#EXT-X-VERSION:3\nhttps://host/stream".reader(), PlaylistFileFormat.M3U)
        }
        assertThrows(InvalidPlaylistFile::class.java) {
            readPlaylistFile("file\u0000".reader(), PlaylistFileFormat.M3U)
        }
    }

    @Test
    fun exactYouTubeIdsDoNotAcceptUnknownDomainsOrArbitraryMediaUrls() {
        val videoId = "v1x2Y3Z4_56"
        assertEquals(videoId, playlistFileVideoId("https://music.youtube.com/watch?v=$videoId"))
        assertEquals(videoId, playlistFileVideoId("https://youtu.be/$videoId"))
        assertNull(playlistFileVideoId("https://youtube.com.example.invalid/watch?v=$videoId"))
        assertNull(playlistFileVideoId("https://youtube.com@example.invalid/watch?v=$videoId"))
        assertNull(playlistFileVideoId("https://example.invalid/music.mp3"))
        assertNull(playlistFileVideoId("file:///etc/hosts"))
    }
}
