package app.podium.opus

import app.podium.VintageSessionGate
import app.podium.core.lyrics.LrcParser
import app.podium.core.lyrics.LyricsAttribution
import app.podium.core.lyrics.LyricsRequest
import app.podium.core.lyrics.LyricsResult
import app.podium.feature.nowplaying.LyricsGateway
import app.podium.feature.nowplaying.loadLyricsSafely
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import app.podium.feature.nowplaying.SpectrumLevels
import app.podium.player.api.AudioPulse
import org.junit.Assert.*
import org.junit.Test

class VintageCorrectionsTest {
    @Test fun activePlaybackConsumesTheFirstBootForTheEntireSession() {
        val session = VintageSessionGate()
        assertFalse(session.claimBoot(playbackStartingOrActive = true))
        assertFalse(session.claimBoot(playbackStartingOrActive = false))
        assertTrue(VintageSessionGate().claimBoot(playbackStartingOrActive = false))
    }

    @Test fun lyricProviderFailureDoesNotEscape() = runBlocking {
        val gateway = object : LyricsGateway {
            override val attribution = LyricsAttribution("Test", "")
            override fun allow() = Unit
            override suspend fun lyrics(request: LyricsRequest): LyricsResult = error("Provider unavailable")
        }
        assertEquals(LyricsResult.Failed, loadLyricsSafely(gateway, LyricsRequest("test|song", "Song", "Artist")))
    }

    @Test fun lyricCancellationIsNotSwallowed() = runBlocking {
        val gateway = object : LyricsGateway {
            override val attribution = LyricsAttribution("Test", "")
            override fun allow() = Unit
            override suspend fun lyrics(request: LyricsRequest): LyricsResult = throw CancellationException("Screen closed")
        }
        try {
            loadLyricsSafely(gateway, LyricsRequest("test|song", "Song", "Artist"))
            fail("Cancellation must propagate")
        } catch (_: CancellationException) { }
    }

    @Test fun bootIsClaimedOnlyOncePerSession() {
        val session = VintageSessionGate()
        assertTrue(session.claimBoot())
        assertFalse(session.claimBoot())
        assertFalse(session.claimBoot())
        assertTrue(VintageSessionGate().claimBoot())
    }

    @Test fun voiceMetadataIsNotDisplayedAndTimingSurvives() {
        val lines = LrcParser.parse("[offset:100]\n[00:02.00]{agent:v1}<00:02.00>Hello <00:02.50>world\n[00:03.00]{agent:v2}{bg}Again")
        assertEquals("Hello world", lines[0].text)
        assertEquals("v1", lines[0].agent)
        assertEquals(1900L, lines[0].startMs)
        assertEquals(2400L, lines[0].words[1].startMs)
        assertEquals("Again", lines[1].text)
        assertEquals("v2", lines[1].agent)
        assertTrue(lines[1].isBackground)
        assertEquals(listOf("Hello"), LrcParser.plain("{agent:v1}Hello")?.lines)
    }

    @Test fun spectrumDoesNotInventMovementFromBassOnly() {
        val levels = SpectrumLevels()
        val pulse = object : AudioPulse { override fun bassAt(positionMs: Long) = 1f }
        assertFalse(levels.read(pulse, 0, 32f))
        assertFalse(levels.hasMotion)
    }

    @Test fun measuredBassLightsCentreAndReleaseReturnsToRest() {
        val levels = SpectrumLevels()
        val pulse = object : AudioPulse {
            override fun bassAt(positionMs: Long) = .25f
            override fun spectrumAt(positionMs: Long, out: FloatArray): Boolean {
                out.fill(0f)
                out[0] = .25f
                return true
            }
        }
        assertTrue(levels.read(pulse, 0, 32f))
        assertTrue(levels.at(.5f) > .1f)
        assertEquals(0f, levels.at(0f), 0f)
        assertEquals(0f, levels.at(1f), 0f)
        val level = levels.at(.5f)
        levels.release(164f)
        assertEquals(level * kotlin.math.exp(-1f), levels.at(.5f), .0001f)
        levels.release(1300f)
        assertFalse(levels.hasMotion)
    }
}
