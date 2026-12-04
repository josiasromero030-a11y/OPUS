package com.mochyy.mochymusic.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.mochyy.mochymusic.ui.screens.DarkMode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OpusAppearanceTest {
    @Test
    fun systemAndExplicitModesResolveIndependently() {
        assertTrue(DarkMode.AUTO.usesDarkColors(systemDark = true))
        assertFalse(DarkMode.AUTO.usesDarkColors(systemDark = false))
        assertTrue(DarkMode.ON.usesDarkColors(systemDark = false))
        assertFalse(DarkMode.OFF.usesDarkColors(systemDark = true))
    }

    @Test
    fun contentAndActionColorsHaveReadableContrast() {
        for (scheme in listOf(LightOpusScheme, DarkOpusScheme)) {
            assertContrast(scheme.onBackground, scheme.background)
            assertContrast(scheme.onSurface, scheme.surface)
            assertContrast(scheme.onSurfaceVariant, scheme.surfaceVariant)
            assertContrast(scheme.onPrimary, scheme.primary)
            assertContrast(scheme.onError, scheme.error)
        }
    }

    @Test
    fun lightArtworkTintLeavesDarkLabelsLegibleAcrossCoverColors() {
        val covers = listOf(Color.Black, Color.White, Color.Red, Color.Yellow, Color.Blue, Color.Cyan)
        val surfaces = listOf(LightOpusScheme.surface, Color(0xFFF8FAFE))
        for (surface in surfaces) {
            for (cover in covers) {
                val background = lightArtworkTint(cover, surface)
                assertContrast(LightOpusScheme.onSurface, background)
                assertContrast(LightOpusScheme.onSurfaceVariant, background)
            }
        }
    }

    private fun assertContrast(ink: Color, background: Color) {
        val inkLuminance = ink.luminance()
        val backgroundLuminance = background.luminance()
        val contrast = (maxOf(inkLuminance, backgroundLuminance) + 0.05f) /
            (minOf(inkLuminance, backgroundLuminance) + 0.05f)
        assertTrue("Expected 4.5:1 for $ink on $background, got $contrast", contrast >= 4.5f)
    }
}
