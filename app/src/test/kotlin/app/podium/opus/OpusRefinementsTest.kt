package app.podium.opus

import app.podium.core.designsystem.shell.vintageBootFrameEnds
import app.podium.core.lyrics.LrcParser
import app.podium.player.api.AudioPulse
import app.podium.player.service.PcmSpectrum
import app.podium.player.service.VintageSpectrumListeners
import app.podium.player.service.VintageSpectrumTap
import com.mochyy.mochymusic.constants.DiscordActivityNameKey
import com.mochyy.mochymusic.constants.DiscordButton2TextKey
import com.mochyy.mochymusic.discord.PresenceSettings
import com.mochyy.mochymusic.ui.theme.artworkAmbientPalette
import androidx.datastore.preferences.core.preferencesOf
import java.nio.ByteBuffer
import java.nio.ByteOrder
import com.mochyy.mochymusic.constants.HomeStyle
import com.mochyy.mochymusic.constants.HomeStyleKey
import com.mochyy.mochymusic.constants.PlayerStyle
import com.mochyy.mochymusic.constants.PlayerStyleKey
import com.mochyy.mochymusic.constants.PlaylistStyleKey
import com.mochyy.mochymusic.constants.migrateOpusPresentationStyles
import androidx.datastore.preferences.core.mutablePreferencesOf
import kotlin.math.PI
import kotlin.math.sin
import org.junit.Assert.*
import org.junit.Test

class OpusRefinementsTest {
    @Test fun pcmWindowsMatchDonorAcrossSinkPacketsAndDoNotCancelOppositeChannels() {
        val rate = 48_000
        for (frequency in listOf(93.75, 468.75, 6000.0)) {
            val original = PcmSpectrum().apply { configure(rate) }
            val adapted = VintageSpectrumTap()
            fun signal(frame: Int) = (0.25 * sin(2.0 * PI * frequency * frame / rate)).toFloat()
            VintageSpectrumListeners.listen().use {
                repeat(2048) { frame -> original.accept(signal(frame), -signal(frame), 50_000L, frame.toLong()) }
                repeat(8) { packet ->
                    val start = packet * 256
                    val samples = pcm(512) { signal(start + it / 2) * if (it % 2 == 0) 1f else -1f }
                    adapted.offer(50_000L + start * 1_000_000L / rate, rate, 2, VintageSpectrumTap.Encoding.FLOAT, samples)
                    assertEquals(0, samples.position())
                }
                val expected = FloatArray(AudioPulse.SPECTRUM_BANDS)
                val actual = FloatArray(AudioPulse.SPECTRUM_BANDS)
                assertTrue(original.read(60, expected))
                assertTrue(adapted.read(60, actual))
                assertArrayEquals(expected, actual, 0f)
                assertTrue(actual.max() > .22f)
                assertFalse(adapted.read(200, actual))
            }
        }
    }

    @Test fun queuedPcmIsAvailableImmediatelyToLateListenersWhileSeekDiscardsEarlierWindows() {
        val tap = VintageSpectrumTap()
        val values = FloatArray(AudioPulse.SPECTRUM_BANDS)
        val rate = 48_000
        // Media3 can deliver two seconds before a newly opened Spectrum starts drawing.
        repeat(100) { packet ->
            val start = packet * 1024
            tap.offer(start * 1_000_000L / rate, rate, 1, VintageSpectrumTap.Encoding.FLOAT, pcm(1024) {
                if (it % 16 < 8) .2f else -.2f
            })
        }
        assertFalse(tap.read(10, values))
        VintageSpectrumListeners.listen().use {
            assertTrue(tap.read(10, values))
            assertTrue(values.max() > .1f)
            assertTrue(tap.read(1900, values))
            val stream = tap.continuity
            tap.clear()
            tap.offer(30_000_000, rate, 1, VintageSpectrumTap.Encoding.FLOAT, pcm(1024) { 0f })
            assertNotSame(stream, tap.continuity)
            assertFalse(tap.read(1900, values))
            assertTrue(tap.read(30_010, values))
            assertTrue(values.all { it == 0f })
        }
        assertFalse(tap.read(30_010, values))
        VintageSpectrumListeners.listen().use { assertTrue(tap.read(30_010, values)) }
    }

    @Test fun presentationMigrationIsIdempotentAndDoesNotTouchOtherSelections() {
        val removed = listOf("IPOD", "TURNTABLE", "BEDSIDE", "BEDSIDE_TILES", "TIMELINE", "SIMPLE_COMPACT")
        for (style in removed) {
            val prefs = mutablePreferencesOf(PlayerStyleKey to style, HomeStyleKey to "MOCHYY", PlaylistStyleKey to "MINIMAL")
            repeat(2) { migrateOpusPresentationStyles(prefs) }
            assertEquals("FLAGSHIP", prefs[PlayerStyleKey])
            assertEquals("HOP_IN", prefs[HomeStyleKey])
            assertEquals("MINIMAL", prefs[PlaylistStyleKey])
        }
        val unchanged = mutablePreferencesOf(PlayerStyleKey to "POSTER", HomeStyleKey to "LISTEN_NOW")
        repeat(2) { migrateOpusPresentationStyles(unchanged) }
        assertEquals("POSTER", unchanged[PlayerStyleKey])
        assertEquals("LISTEN_NOW", unchanged[HomeStyleKey])
        assertEquals(HomeStyle.HOP_IN, HomeStyle.entries.first())
        assertTrue(PlayerStyle.selectorColumns.flatten().none { it.retired })
        assertEquals("Vintage", PlayerStyle.IPOD.selectorName)
    }

    private fun pcm(samples: Int, value: (Int) -> Float): ByteBuffer =
        ByteBuffer.allocate(samples * Float.SIZE_BYTES).order(ByteOrder.LITTLE_ENDIAN).apply {
            repeat(samples) { putFloat(value(it)) }
            flip()
        }

    @Test fun repeatedLrcTimestampsKeepWordTimesWithoutRecursiveRegexStack() {
        val source = "[00:02.00]".repeat(12_000) + "<00:02.10>Hello <00:02.50>world"
        val lyrics = LrcParser.synced(source)!!
        assertEquals(12_000, lyrics.lines.size)
        assertEquals(listOf(2100L, 2500L), lyrics.lines.last().words.map { it.startMs })
        assertEquals("Hello world", lyrics.lines.last().text)
        assertEquals(listOf("Plain lyric"), LrcParser.plain("Plain lyric")?.lines)
        assertNull(LrcParser.synced("[bad] blank"))
    }

    @Test fun vintageGifTimelinePreservesIntroHoldsAndLastFrame() {
        val ends = vintageBootFrameEnds()
        assertEquals(92, ends.size)
        assertEquals(170, ends.first())
        assertEquals(370, ends[78] - ends[77])
        assertEquals(40, ends[80] - ends[79])
        assertEquals(3500, ends[90])
        assertEquals(3700, ends[91])
    }

    @Test fun albumPalettePrefersSharedHueCoverageAndKeepsAuthenticPastelsAndGreys() {
        val sampleMain = 0xff287ace.toInt()
        val sampleAccent = 0xffefabc0.toInt()
        val shades = intArrayOf(sampleMain, 0xff336fbd.toInt(), 0xff2d81cd.toInt())
        val mixed = IntArray(400) { if (it < 48) sampleAccent else shades[it % shades.size] }
        val palette = artworkAmbientPalette(mixed, 20, 20)
        assertTrue(palette.first() in shades)
        assertTrue(palette.all { it in mixed })
        for (color in listOf(sampleAccent, 0xff929292.toInt(), 0xffba3920.toInt(), 0xff55985c.toInt(), 0xff6552b9.toInt())) {
            assertEquals(listOf(color), artworkAmbientPalette(IntArray(64) { color }, 8, 8))
        }
        assertTrue(artworkAmbientPalette(IntArray(64), 8, 8).isEmpty())
    }

    @Test fun discordUpdatesFormerDefaultsAndKeepsCustomCopy() {
        val defaults = PresenceSettings.from(preferencesOf(
            DiscordActivityNameKey to "{artist} on Mochy", DiscordButton2TextKey to "Open Mochy",
        ))
        assertEquals("{artist} on {app}", defaults.name)
        assertEquals("Open OPUS", defaults.button2.text)
        val custom = PresenceSettings.from(preferencesOf(
            DiscordActivityNameKey to "My handwritten status", DiscordButton2TextKey to "Read more",
        ))
        assertEquals("My handwritten status", custom.name)
        assertEquals("Read more", custom.button2.text)
    }
}
