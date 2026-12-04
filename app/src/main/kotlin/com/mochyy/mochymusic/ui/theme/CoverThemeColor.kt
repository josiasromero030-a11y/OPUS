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
                // Quantize only for grouping. Each representative is an actual image pixel.
                val counts = IntArray(4096)
                val reps = IntArray(4096)
                val regionCounts = Array(4) { IntArray(4096) }
                val stride = maxOf(1, maxOf(w, h) / 160)
                for (y in 0 until h step stride) {
                    for (x in 0 until w step stride) {
                        val p = pixels[y * w + x]
                        if ((p ushr 24) < 224) continue
                        val key = ((p ushr 20) and 15) * 256 + ((p ushr 12) and 15) * 16 + ((p ushr 4) and 15)
                        counts[key]++
                        reps[key] = p
                        regionCounts[(if (y < h / 2) 0 else 2) + (if (x < w / 2) 0 else 1)][key]++
                    }
                }
                val occupied = counts.indices.filter { counts[it] > 0 }
                val total = counts.sum().coerceAtLeast(1)
                fun score(k: Int, population: Int): Float {
                    val c = Color(reps[k])
                    val high = maxOf(c.red, c.green, c.blue)
                    val low = minOf(c.red, c.green, c.blue)
                    val chroma = high - low
                    // Prefer substantial chromatic regions without discarding neutral artwork.
                    return population * (0.75f + chroma * 1.9f)
                }
                val ranked = occupied.sortedByDescending { score(it, counts[it]) }
                // Rank hue families by their combined coverage. A bright flame or a skin
                // highlight should not win merely because its pixels share a single RGB bin.
                val families = Array(12) { mutableListOf<Int>() }
                val hsl = FloatArray(3)
                for (k in occupied) {
                    val c = Color(reps[k])
                    val chroma = maxOf(c.red, c.green, c.blue) - minOf(c.red, c.green, c.blue)
                    if (chroma < 0.11f) continue
                    ColorUtils.colorToHSL(reps[k], hsl)
                    families[((hsl[0] + 15f) / 30f).toInt() % 12].add(k)
                }
                val dominantFamily = families.maxByOrNull { family ->
                    family.sumOf { score(it, counts[it]).toDouble() }
                }.orEmpty()
                val dominant = if (dominantFamily.sumOf { counts[it] } >= total * 0.08f)
                    dominantFamily.maxByOrNull { score(it, counts[it]) }
                else ranked.firstOrNull()
                val chosen = mutableListOf<Color>()
                fun add(k: Int) {
                    val c = Color(reps[k])
                    if (chosen.none {
                        val dr = it.red - c.red
                        val dg = it.green - c.green
                        val db = it.blue - c.blue
                        dr * dr + dg * dg + db * db < 0.045f
                    }) chosen.add(c)
                }
                dominant?.let(::add)
                for (region in regionCounts) {
                    if (chosen.size >= 5) break
                    val winner = occupied.filter { region[it] > 0 && counts[it] >= total * 0.012f }
                        .maxByOrNull { score(it, region[it]) }
                    winner?.let(::add)
                }
                for (k in ranked) {
                    if (chosen.size >= 5) break
                    if (counts[k] >= total * 0.012f) add(k)
                }
                chosen.toList()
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
