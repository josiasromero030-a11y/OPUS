package app.podium.core.designsystem.tonal

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import app.podium.core.designsystem.theme.PodiumTheme
import app.podium.core.designsystem.theme.PodiumMotion
import app.podium.core.designsystem.theme.oklchInGamut
import app.podium.core.designsystem.theme.srgbToOklab
import kotlin.math.*

/** Two pigment tones, not a blurred image. Only Now Playing opts into this palette. */
data class PlaybackPalette(val top: Color, val bottom: Color, val lightTop: Color, val lightBottom: Color,
    val controls: TonePalette, val hue: Double?) {
    companion object {
        val Neutral = PlaybackPalette(Color(0xFF34373C), Color(0xFF15171C), Color(0xFFF2F3F5), Color(0xFFE0E3E7), TonePalette.Neutral, null)

        fun fromPixels(pixels: IntArray): PlaybackPalette {
            val weights = DoubleArray(36)
            val aBins = DoubleArray(36)
            val bBins = DoubleArray(36)
            val counts = IntArray(36)
            var eligible = 0
            var meanA = 0.0; var meanB = 0.0; var meanL = 0.0
            for (pixel in pixels) {
                if (pixel ushr 24 < 128) continue
                val (l, a, b) = srgbToOklab(pixel)
                // Black, white and specular highlights don't choose the colour.
                if (l < 0.16 || l > 0.95) continue
                eligible++
                meanA += a; meanB += b; meanL += l
                val chroma = hypot(a, b)
                if (chroma < 0.018) continue
                val hue = (Math.toDegrees(atan2(b, a)) + 360.0) % 360.0
                val bin = (hue / 10).toInt().coerceIn(0, 35)
                val weight = chroma.coerceAtMost(0.26) * (1 - abs(l - 0.58) * 0.55)
                weights[bin] += weight
                aBins[bin] += a * weight; bBins[bin] += b * weight
                counts[bin]++
            }
            if (eligible == 0) return Neutral
            fun neighbours(i: Int) = listOf((i + 35) % 36, i, (i + 1) % 36)
            // A recognisable colour detail can win; an isolated bright pixel cannot.
            val minimum = maxOf(3, ceil(eligible * 0.018).toInt())
            val best = (0 until 36).filter { neighbours(it).sumOf { j -> counts[j] } >= minimum }
                .maxByOrNull { neighbours(it).sumOf { j -> weights[j] } } ?: return Neutral
            val family = neighbours(best)
            val w = family.sumOf { weights[it] }
            if (w <= 0) return Neutral
            val a = family.sumOf { aBins[it] } / w
            val b = family.sumOf { bBins[it] } / w
            val h = (Math.toDegrees(atan2(b, a)) + 360) % 360
            val share = family.sumOf { counts[it] }.toDouble() / eligible
            var chroma = (hypot(a, b) * (0.50 + sqrt(share)).coerceAtMost(1.0) * 0.9).coerceAtMost(0.20)
            if (share > 0.55 && hypot(a,b) > 0.025) chroma = maxOf(chroma, 0.065)
            val topHue = if (hypot(meanA,meanB) > 0.001) (Math.toDegrees(atan2(meanB,meanA)) + 360) % 360 else h
            val topChroma = (hypot(meanA, meanB) / eligible * 0.32).coerceAtMost(0.045)
            var topL = (0.46 + meanL / eligible * 0.06).coerceIn(0.46, 0.51)
            var top = oklchInGamut(topL, topChroma, topHue)
            while (top.luminance() > 0.115f && topL > 0.40) {
                topL -= 0.005
                top = oklchInGamut(topL, topChroma, topHue)
            }
            val bottomL = 0.34 + min(chroma / 0.18, 1.0) * 0.10 - if (h in 200.0..310.0) 0.04 else 0.0
            val seed = TonePalette.toned(h, maxOf(chroma, 0.025))
            val accent = oklchInGamut(0.86, min(chroma * 0.55, 0.085), h)
            return PlaybackPalette(top, oklchInGamut(bottomL, chroma, h),
                oklchInGamut(0.96, min(topChroma, 0.015), topHue), oklchInGamut(0.87, min(chroma * 0.25, 0.035), h),
                seed.copy(accent = accent, onAccent = oklchInGamut(0.20, 0.02, h)), h)
        }
    }
}

/** The same cached palette crossfades on skip; no images, drifting blobs or work on progress ticks. */
@Composable
fun PlaybackBackdrop(palette: PlaybackPalette?, modifier: Modifier = Modifier) {
    val dark = PodiumTheme.colors.isDark
    val fallback = PodiumTheme.colors.canvas
    val spec = tween<Color>(if (PodiumTheme.motion.reduced) 0 else TONE_MILLIS, easing = PodiumMotion.Standard)
    val top = animateColorAsState(palette?.let { if (dark) it.top else it.lightTop } ?: fallback, spec, label = "playbackTop")
    val bottom = animateColorAsState(palette?.let { if (dark) it.bottom else it.lightBottom } ?: fallback, spec, label = "playbackBottom")
    Box(modifier.drawBehind {
        drawRect(Brush.verticalGradient(listOf(top.value, lerp(top.value, bottom.value, 0.52f), bottom.value)))
    })
}
