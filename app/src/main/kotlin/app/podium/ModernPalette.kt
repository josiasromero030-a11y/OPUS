package app.podium

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.unit.dp
import app.podium.core.designsystem.artwork.rememberArtworkState
import app.podium.core.designsystem.theme.PodiumTheme
import app.podium.core.designsystem.theme.PodiumColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal val LocalModernBackdropProvided = staticCompositionLocalOf { false }

internal val LightCollectionActiveInk = Color(0xFF073B63)

/** The player's artwork colours and the contrasting ink shared by both displays. */
internal data class ModernPalette(val top: Color, val side: Color, val bottom: Color) {
    val secondary get() = Color.White.copy(alpha = .80f)
    val accent get() = lerp(bottom, Color.White, .62f)
    companion object { val Neutral = ModernPalette(Color(0xFF25262A), Color(0xFF202124), Color(0xFF17181B)) }
}

internal fun ModernPalette.shellDisplayColors(base: PodiumColors): PodiumColors = base.copy(
    isDark = true, canvas = top, canvasRaised = side,
    labelPrimary = Color.White, labelSecondary = secondary, labelTertiary = secondary,
    highlight = accent, highlightText = accent, onHighlight = top,
)

private val paletteCache = object : LinkedHashMap<Pair<String?, Int>, ModernPalette>(64, .75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Pair<String?, Int>, ModernPalette>?) = size > 64
}

/** Select saturated colour populations, not an average which turns multicolour covers grey. */
internal fun analyseModernPalette(bitmap: Bitmap, sampleGrid: Int = 16): ModernPalette {
    val grid = sampleGrid.coerceIn(16, 32)
    val copy = if (bitmap.config == Bitmap.Config.HARDWARE) bitmap.copy(Bitmap.Config.ARGB_8888, false) else bitmap
    try {
        data class Sample(val hue: Float, val saturation: Float, val value: Float, val y: Int)
        val samples = buildList {
            val hsv = FloatArray(3)
            for (y in 0 until grid) for (x in 0 until grid) {
                val pixel = copy.getPixel(((x + .5f) * copy.width / grid).toInt().coerceAtMost(copy.width - 1), ((y + .5f) * copy.height / grid).toInt().coerceAtMost(copy.height - 1))
                android.graphics.Color.colorToHSV(pixel, hsv)
                if (hsv[1] >= .18f && hsv[2] >= .16f) add(Sample(hsv[0], hsv[1], hsv[2], y))
            }
        }
        if (samples.isEmpty()) return ModernPalette.Neutral
        fun population(pool: List<Sample>, separateFrom: Float? = null): Sample = pool.groupBy { (it.hue / 24).toInt() }.values.maxBy { cluster ->
            val hue = cluster.map { it.hue }.average().toFloat()
            val distance = separateFrom?.let { kotlin.math.abs(hue - it).let { delta -> minOf(delta, 360f - delta) } } ?: 0f
            // Preserve a substantial second colour, rather than choosing the same population
            // in every region. Frequency still prevents a tiny accent from taking over.
            cluster.size * (1f + distance / 45f)
        }.let { cluster ->
            cluster[cluster.size / 2].copy(saturation = cluster.map { it.saturation }.average().toFloat(), value = cluster.map { it.value }.average().toFloat())
        }
        val main = population(samples)
        val upper = population(samples.filter { it.y < grid * 7 / 16 }.ifEmpty { samples })
        val lower = population(samples.filter { it.y >= grid * 12 / 16 }.ifEmpty { samples }, upper.hue)
        fun shade(s: Sample, valueScale: Float): Color {
            val value = (s.value * valueScale).coerceIn(.25f, .52f)
            val hsv = floatArrayOf(s.hue, s.saturation.coerceIn(.32f, .86f), value)
            var color = Color(android.graphics.Color.HSVToColor(hsv))
            // Secondary text remains readable even on a yellow or green cover.
            repeat(3) { if (color.luminance() > .095f) color = lerp(Color.Black, color, .88f) }
            return color
        }
        return ModernPalette(shade(upper, .54f), shade(main, .58f), shade(lower, .62f))
    } finally { if (copy !== bitmap) copy.recycle() }
}

@Composable
internal fun rememberModernPalette(uri: String?, sampleGrid: Int = 16): ModernPalette {
    val cacheKey = uri to sampleGrid
    val art = rememberArtworkState(uri, if (sampleGrid > 16) 160.dp else 96.dp)
    val target by produceState(synchronized(paletteCache) { paletteCache[cacheKey] } ?: ModernPalette.Neutral, cacheKey, art.bitmap, art.settled) {
        if (uri == null) { value = ModernPalette.Neutral; return@produceState }
        synchronized(paletteCache) { paletteCache[cacheKey] }?.let { value = it; return@produceState }
        val image = art.bitmap ?: run { if (art.settled) value = ModernPalette.Neutral; return@produceState }
        val palette = withContext(Dispatchers.Default) { analyseModernPalette(image.asAndroidBitmap(), sampleGrid) }
        synchronized(paletteCache) { paletteCache[cacheKey] = palette }
        value = palette
    }
    val duration = if (PodiumTheme.motion.reduced) 0 else 650
    val top by animateColorAsState(target.top, tween(duration), label = "modern top colour")
    val side by animateColorAsState(target.side, tween(duration), label = "modern side colour")
    val bottom by animateColorAsState(target.bottom, tween(duration), label = "modern bottom colour")
    return ModernPalette(top, side, bottom)
}

/** Pick a real, opaque edge pixel from the dominant background colour population.
 * The upper lateral margins avoid the central face and lower clothing; no theme tint is applied.
 */
internal fun analyseArtistBackground(bitmap: Bitmap): Color? {
    val copy = if (bitmap.config == Bitmap.Config.HARDWARE) bitmap.copy(Bitmap.Config.ARGB_8888, false) else bitmap
    try {
        val grid = 32
        val samples = buildList<Int> {
            for (y in 0 until 24) for (x in 0 until grid) {
                if (x in 6..25 && y >= 3) continue
                val pixel = copy.getPixel(
                    ((x + .5f) * copy.width / grid).toInt().coerceAtMost(copy.width - 1),
                    ((y + .5f) * copy.height / grid).toInt().coerceAtMost(copy.height - 1))
                if (android.graphics.Color.alpha(pixel) == 255) add(pixel)
            }
        }
        val cluster = samples.groupBy {
            (android.graphics.Color.red(it) / 32) * 64 +
                (android.graphics.Color.green(it) / 32) * 8 + android.graphics.Color.blue(it) / 32
        }.values.maxByOrNull { it.size } ?: return null
        val r = cluster.map { android.graphics.Color.red(it) }.average()
        val g = cluster.map { android.graphics.Color.green(it) }.average()
        val b = cluster.map { android.graphics.Color.blue(it) }.average()
        val pixel = cluster.minByOrNull {
            val dr = android.graphics.Color.red(it) - r
            val dg = android.graphics.Color.green(it) - g
            val db = android.graphics.Color.blue(it) - b
            dr * dr + dg * dg + db * db
        } ?: return null
        return Color(pixel)
    } finally { if (copy !== bitmap) copy.recycle() }
}

@Composable
internal fun rememberArtistBackground(uri: String?): Color? {
    val art = rememberArtworkState(uri, 160.dp)
    val image = art.bitmap
    val sampled by key(uri, image) {
        produceState<Color?>(null) {
            if (uri != null && image != null) value = withContext(Dispatchers.Default) {
                analyseArtistBackground(image.asAndroidBitmap())
            }
        }
    }
    return sampled
}

internal fun artistContrastInk(background: Color): Color =
    if (background.luminance() > .179f) Color(0xFF101010) else Color.White

/** Fade to the neutral canvas as the artwork/header scrolls away, including on a fling.
 * Use the actual first item's measured height rather than a device-specific scroll distance.
 */
internal fun collectionScrollFade(index: Int, offset: Int, headerSize: Int): Float =
    if (index > 0) 1f else (offset.toFloat() / headerSize.coerceAtLeast(1)).coerceIn(0f, 1f)

@Composable
internal fun rememberCollectionScrollFade(state: LazyListState): Float {
    val fraction by remember(state) { derivedStateOf {
        val height = state.layoutInfo.visibleItemsInfo.firstOrNull { it.index == 0 }?.size ?: 1
        collectionScrollFade(state.firstVisibleItemIndex, state.firstVisibleItemScrollOffset, height)
    } }
    return fraction
}

/** Artist atmosphere uses the whole portrait palette, with the background edge as an anchor.
 * Theme-specific tones stay readable; scroll fades all three stops together, never a flat fill.
 */
internal fun artistAtmospherePalette(palette: ModernPalette, edge: Color?, light: Boolean, fade: Float): ModernPalette {
    val neutral = if (light) Color.White else Color.Black
    val anchor = lerp(palette.top, edge ?: palette.top, .24f)
    fun tone(color: Color, lightMix: Float): Color {
        if (light) return lightCollectionTint(color, neutral, lightMix)
        var dark = color
        repeat(8) { if (dark.luminance() > .12f) dark = lerp(dark, Color.Black, .18f) }
        return dark
    }
    val fraction = fade.coerceIn(0f, 1f)
    return ModernPalette(
        lerp(tone(anchor, .26f), neutral, fraction),
        lerp(tone(palette.side, .39f), neutral, fraction),
        lerp(tone(palette.bottom, .52f), neutral, fraction),
    )
}

internal fun Modifier.artistAtmosphere(palette: ModernPalette): Modifier = drawWithCache {
    val brush = Brush.verticalGradient(0f to palette.top, .46f to palette.side, 1f to palette.bottom)
    onDrawBehind { drawRect(brush) }
}

/** Extend the collection colours through the controls and the opening rows. */
internal fun Modifier.modernCollectionGradient(palette: ModernPalette, surface: Color, light: Boolean, scrollFade: Float = 0f): Modifier =
    drawWithCache {
        val header = if (light) lightCollectionTint(palette.top, surface, .32f) else palette.top
        val body = if (light) lightCollectionTint(palette.side, surface, .43f) else lerp(palette.side, surface, .25f)
        val lower = if (light) lightCollectionTint(palette.bottom, surface, .65f) else lerp(palette.bottom, surface, .65f)
        val tail = lerp(palette.bottom, surface, if (light) .88f else .84f)
        val brush = Brush.verticalGradient(0f to lerp(header, surface, scrollFade),
            .32f to lerp(body, surface, scrollFade), .57f to lerp(lower, surface, scrollFade),
            .81f to lerp(tail, surface, scrollFade), 1f to surface)
        onDrawBehind { drawRect(brush) }
    }

internal fun lightCollectionTint(color: Color, surface: Color, fade: Float): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(color.toArgb(), hsv)
    // Lift the existing hue before blending. A darker mix alone muddies dark and very saturated art.
    val chromatic = if (hsv[1] < .15f) color else Color.hsv(hsv[0], (hsv[1] * 1.14f).coerceAtMost(.87f), hsv[2].coerceAtLeast(.71f))
    val mix = if (hsv[1] < .15f) maxOf(fade, .68f) else fade
    var tint = lerp(chromatic, surface, mix)
    // Keep the dark body and secondary labels legible on covers with a deep blue or violet tint.
    repeat(6) { if (tint.luminance() < .43f) tint = lerp(tint, surface, .12f) }
    return tint
}

@Composable
internal fun ModernBackdrop(uri: String?, modifier: Modifier = Modifier, palette: ModernPalette = rememberModernPalette(uri)) {
    Spacer(modifier.drawWithCache {
        val w = size.width
        val h = size.height
        val night = Color(0xFF090C14)
        val foundation = Brush.verticalGradient(
            0f to lerp(palette.top, night, .12f),
            .43f to lerp(palette.side, night, .32f),
            .76f to lerp(palette.bottom, night, .64f),
            1f to lerp(palette.bottom, night, .83f),
        )
        val coverLight = Brush.radialGradient(
            listOf(palette.top.copy(alpha = .54f), Color.Transparent),
            center = Offset(w * .15f, h * .13f), radius = (maxOf(w, h * .5f) * .9f).coerceAtLeast(1f),
        )
        val lowerLight = Brush.radialGradient(
            listOf(palette.bottom.copy(alpha = .36f), Color.Transparent),
            center = Offset(w * .9f, h * .61f), radius = (maxOf(w, h * .4f) * .84f).coerceAtLeast(1f),
        )
        onDrawBehind {
            drawRect(foundation)
            drawRect(coverLight)
            drawRect(lowerLight)
        }
    })
}
