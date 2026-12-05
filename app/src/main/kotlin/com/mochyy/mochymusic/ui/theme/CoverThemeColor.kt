// CoverThemeColor.kt

package com.mochyy.mochymusic.ui.theme

import android.content.Context
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * a screen's theme colour taken from its cover: the colour most of the cover's *bottom* is made of,
 * sampled without a theme tint. sampling the bottom is what lets the cover fade into the
 * background without a visible seam.
 */
enum class CoverColorSample { BOTTOM, COLLECTION, ARTIST }

object CoverThemeColor {
    private val cache = LruCache<String, Int>(96)

    private fun cacheKey(url: String, sample: CoverColorSample) = "${sample.name}:$url"

    fun cached(url: String?, sample: CoverColorSample = CoverColorSample.BOTTOM): Color? = url?.let { cache.get(cacheKey(it, sample)) }?.let { Color(it) }

    suspend fun extract(context: Context, url: String, sample: CoverColorSample = CoverColorSample.BOTTOM): Color? {
        cached(url, sample)?.let { return it }
        return try {
            withContext(Dispatchers.IO) {
                val request = ImageRequest.Builder(context)
                    .data(url)
                    .size(112, 112)
                    .allowHardware(false)
                    .memoryCachePolicy(coil3.request.CachePolicy.DISABLED)
                    .build()
                val bitmap = context.imageLoader.execute(request).image?.toBitmap() ?: return@withContext null
                val argb = withContext(Dispatchers.Default) {
                    fun swatches(left: Int, top: Int, right: Int, bottom: Int) =
                        Palette.from(bitmap).setRegion(left, top, right, bottom)
                            .maximumColorCount(16).generate().swatches
                    val w = bitmap.width
                    val h = bitmap.height
                    val candidates = when (sample) {
                        CoverColorSample.BOTTOM -> swatches(0, (h * 0.62f).toInt(), w, h)
                        CoverColorSample.COLLECTION -> swatches(0, 0, w, h)
                        CoverColorSample.ARTIST -> {
                            val edge = (w * 0.24f).toInt().coerceAtLeast(1)
                            val height = (h * 0.75f).toInt().coerceAtLeast(1)
                            swatches(0, 0, edge, height) + swatches(w - edge, 0, w, height)
                        }
                    }
                    candidates.maxByOrNull {
                        if (sample == CoverColorSample.BOTTOM) it.population.toFloat()
                        else it.population * (0.85f + it.hsl[1] * 0.65f)
                    }?.rgb
                } ?: return@withContext null
                cache.put(cacheKey(url, sample), argb)
                Color(argb)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    // keep the hue, cap the lightness so white text always reads, and never fall to flat black
    internal fun darken(argb: Int): Int {
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(argb, hsl)
        hsl[1] = (hsl[1] * 0.9f).coerceAtMost(0.62f)
        hsl[2] = (hsl[2] * 0.5f).coerceIn(0.09f, 0.3f)
        return ColorUtils.HSLToColor(hsl)
    }
}

/** null until the cover has been sampled (instantly, if it was seen before) */
@Composable
fun rememberCoverThemeColor(url: String?, originalTone: Boolean = false, sample: CoverColorSample = CoverColorSample.BOTTOM): State<Color?> {
    val context = LocalContext.current
    val state = remember(url, sample) { mutableStateOf(CoverThemeColor.cached(url, sample)) }
    LaunchedEffect(url, sample) {
        if (url != null && state.value == null) {
            state.value = CoverThemeColor.extract(context, url, sample)
        }
    }
    return remember(state, originalTone) {
        androidx.compose.runtime.derivedStateOf {
            state.value?.let { if (originalTone) it else Color(CoverThemeColor.darken(it.toArgb())) }
        }
    }
}


/** Original-image palette. No theme-dependent tone mapping or synthetic hue. */
private val AmbientPaletteCache = LruCache<String, List<Color>>(96)

internal suspend fun extractArtworkAmbientColors(context: Context, url: String): List<Color> {
    AmbientPaletteCache.get(url)?.let { return it }
    return try {
        val colors = withContext(Dispatchers.IO) {
            val request = ImageRequest.Builder(context).data(url).size(160, 160).allowHardware(false).build()
            val bitmap = context.imageLoader.execute(request).image?.toBitmap() ?: return@withContext emptyList<Color>()
            withContext(Dispatchers.Default) {
                val w = bitmap.width
                val h = bitmap.height
                val pixels = IntArray(w * h)
                bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
                artworkAmbientPalette(pixels, w, h).map { Color(it) }
            }
        }
        if (colors.isNotEmpty()) AmbientPaletteCache.put(url, colors)
        colors
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        emptyList()
    }
}

/** Palette candidates are actual pixels. Quantization is only used to count nearby shades. */
internal fun artworkAmbientPalette(pixels: IntArray, width: Int, height: Int): List<Int> {
    val counts = IntArray(4096)
    val representatives = IntArray(4096)
    val regions = Array(4) { IntArray(4096) }
    val stride = maxOf(1, maxOf(width, height) / 160)
    for (y in 0 until height step stride) {
        for (x in 0 until width step stride) {
            val pixel = pixels[y * width + x]
            if (pixel ushr 24 < 224) continue
            val bin = ((pixel ushr 20) and 15) * 256 + ((pixel ushr 12) and 15) * 16 + ((pixel ushr 4) and 15)
            counts[bin]++
            representatives[bin] = pixel
            regions[(if (y < height / 2) 0 else 2) + (if (x < width / 2) 0 else 1)][bin]++
        }
    }
    val bins = counts.indices.filter { counts[it] > 0 }
    if (bins.isEmpty()) return emptyList()
    val total = counts.sum()
    val hue = FloatArray(counts.size)
    val chroma = FloatArray(counts.size)
    val hsl = FloatArray(3)
    for (bin in bins) {
        val pixel = representatives[bin]
        val red = pixel ushr 16 and 255
        val green = pixel ushr 8 and 255
        val blue = pixel and 255
        ColorUtils.RGBToHSL(red, green, blue, hsl)
        hue[bin] = hsl[0]
        chroma[bin] = (maxOf(red, green, blue) - minOf(red, green, blue)) / 255f
    }
    val colored = bins.filter { chroma[it] >= .055f }
    // Overlapping hue ranges keep reds wrapping through 0° and adjacent shades from competing.
    fun hueDistance(a: Float, b: Float): Float {
        val absolute = kotlin.math.abs(a - b)
        return minOf(absolute, 360f - absolute)
    }
    val strongest = (0 until 24).maxByOrNull { slot ->
        colored.sumOf { bin -> counts[bin] * (1.0 - hueDistance(hue[bin], slot * 15f) / 38.0).coerceAtLeast(0.0) }
    } ?: 0
    val main = colored.filter { hueDistance(hue[it], strongest * 15f) < 38f }
    fun weight(bin: Int, population: Int) = population * (1f + chroma[bin] * .36f)
    val dominant = if (main.sumOf { counts[it] } >= total * .18f)
        main.maxByOrNull { weight(it, counts[it]) }
    else bins.maxByOrNull { counts[it] }
    val chosen = ArrayList<Int>(5)
    fun add(bin: Int) {
        val value = representatives[bin]
        if (chosen.none { other ->
                val r = (other ushr 16 and 255) - (value ushr 16 and 255)
                val g = (other ushr 8 and 255) - (value ushr 8 and 255)
                val b = (other and 255) - (value and 255)
                r * r + g * g + b * b < 2_926
            }) chosen.add(value)
    }
    dominant?.let(::add)
    // Small isolated patches remain detail in the artwork rather than tinting a whole screen.
    val substantial = bins.filter { counts[it] >= total * .045f }
    for (region in regions) {
        if (chosen.size >= 5) break
        substantial.filter { region[it] > 0 }
            .maxByOrNull { weight(it, region[it]) }?.let(::add)
    }
    for (bin in substantial.sortedByDescending { weight(it, counts[it]) }) {
        if (chosen.size >= 5) break
        add(bin)
    }
    return chosen
}

@Composable
internal fun rememberArtworkAmbientColors(url: String?): State<List<Color>> {
    val context = LocalContext.current
    val state = remember(url) { mutableStateOf(url?.let { AmbientPaletteCache.get(it) }.orEmpty()) }
    LaunchedEffect(url) {
        if (!url.isNullOrBlank() && state.value.isEmpty()) {
            state.value = extractArtworkAmbientColors(context, url)
        }
    }
    return state
}
