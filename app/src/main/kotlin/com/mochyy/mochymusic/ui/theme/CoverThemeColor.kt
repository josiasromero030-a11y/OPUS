// CoverThemeColor.kt

package com.mochyy.mochymusic.ui.theme

import app.podium.analyseModernPalette
import app.podium.ModernPalette
import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.ColorUtils
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val vintageCoverCache = LruCache<String, ModernPalette>(96)

/** Same extraction and roles as Vintage's Now Playing. Missing artwork keeps the caller's fallback. */
internal fun Bitmap.vintageCoverColors(): ModernPalette = analyseModernPalette(this)

internal val ModernPalette.gradientColors: List<Color>
    get() = listOf(top, side, bottom)

internal suspend fun vintageCoverColors(context: Context, url: String?): ModernPalette? {
    if (url.isNullOrBlank()) return null
    vintageCoverCache.get(url)?.let { return it }
    return try {
        val bitmap = withContext(Dispatchers.IO) {
            val request = ImageRequest.Builder(context).data(url).size(160, 160).allowHardware(false).build()
            context.imageLoader.execute(request).image?.toBitmap()
        } ?: return null
        withContext(Dispatchers.Default) { bitmap.vintageCoverColors() }.also { vintageCoverCache.put(url, it) }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
}

@Composable
internal fun rememberCoverThemeColor(url: String?): State<Color?> {
    val context = LocalContext.current
    val state = remember(url) { mutableStateOf(url?.let { vintageCoverCache.get(it) }?.side) }
    LaunchedEffect(url) {
        if (state.value == null) state.value = vintageCoverColors(context, url)?.side
    }
    return state
}

/** Original-image palette. No theme-dependent tone mapping or synthetic hue. */
private val AmbientPaletteCache = LruCache<String, List<Color>>(96)

internal suspend fun extractLikedArtworkColors(context: Context, url: String): List<Color> {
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
    val state = remember(url) { mutableStateOf(url?.let { vintageCoverCache.get(it) }?.let { listOf(it.side, it.top, it.bottom) }.orEmpty()) }
    LaunchedEffect(url) {
        if (!url.isNullOrBlank() && state.value.isEmpty()) {
            state.value = vintageCoverColors(context, url)?.let { listOf(it.side, it.top, it.bottom) }.orEmpty()
        }
    }
    return state
}
