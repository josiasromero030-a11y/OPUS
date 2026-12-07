package app.podium.opus

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import app.podium.core.designsystem.tonal.AtmosphereField
import com.mochyy.mochymusic.ui.theme.DarkOpusScheme
import com.mochyy.mochymusic.ui.theme.LightOpusScheme
import com.mochyy.mochymusic.ui.theme.OpusAccentForeground
import com.mochyy.mochymusic.ui.theme.transitioningArtworkForeground
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OpusUpdate04Test {
    @Test fun playbackFieldPreservesArtworkColorAndContrast() {
        val redAndCyan = IntArray(32 * 32) { position ->
            if (position % 32 < 16) 0xfff03030.toInt() else 0xff30f0ff.toInt()
        }
        val field = AtmosphereField.renderPlayback(redAndCyan, 32, 32)
        val size = AtmosphereField.PLAYBACK_SIZE
        assertEquals(size * size, field.size)
        assertNotEquals(field[(size / 2) * size + 4], field[(size / 2) * size + size - 5])
        assertTrue(field.all { (1.05f / (Color(it).luminance() + 0.05f)) >= 4.5f })
    }

    @Test fun navigationUsesTheUnmodifiedAccentInBothThemes() {
        val vintageBlue = Color(0xff65b9f2)
        assertEquals(vintageBlue, DarkOpusScheme.primary)
        assertEquals(vintageBlue, LightOpusScheme.primary)
        assertEquals(vintageBlue, OpusAccentForeground)
    }

    @Test fun artworkTextHasIntermediateColorsAndKeepsItsEndpoints() {
        val lightInk = LightOpusScheme.onSurface
        val lightening = listOf(0.40f, 0.43f, 0.45f, 0.48f, 0.52f).map {
            transitioningArtworkForeground(Color(it, it, it), lightInk).luminance()
        }
        assertTrue(lightening.zipWithNext().all { (from, to) -> from >= to })
        assertTrue(lightening.distinct().size > 2)
        assertEquals(Color.White, transitioningArtworkForeground(Color.Black))
        assertEquals(lightInk, transitioningArtworkForeground(Color.White))
    }
}
