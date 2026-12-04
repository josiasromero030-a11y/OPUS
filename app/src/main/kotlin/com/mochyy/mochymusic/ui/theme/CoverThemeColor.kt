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


/** Several independently sampled tones, rather than tinting the whole page with one swatch. */
private val AmbientPaletteCache = LruCache<String, List<Color>>(96)

@Composable
internal fun rememberArtworkAmbientColors(url: String?, surface: Color, foreground: Color, dark: Boolean): State<List<Color>> {
    val context = LocalContext.current
    val raw = androidx.compose.runtime.produceState(initialValue = emptyList<Color>(), url) {
        value = emptyList()
        val key = url?.takeIf { it.isNotBlank() } ?: return@produceState
        AmbientPaletteCache.get(key)?.let { value = it; return@produceState }
        try {
            val colors = withContext(Dispatchers.IO) {
                val request = ImageRequest.Builder(context).data(key).size(128, 128).allowHardware(false).build()
                val bitmap = context.imageLoader.execute(request).image?.toBitmap() ?: return@withContext emptyList<Color>()
                withContext(Dispatchers.Default) {
                    val w = bitmap.width
                    val h = bitmap.height
                    val all = Palette.from(bitmap).maximumColorCount(24).generate().swatches
                    val regions = listOf(
                        intArrayOf(0, 0, w, h),
                        intArrayOf(0, 0, (w / 2).coerceAtLeast(1), h),
                        intArrayOf(w / 2, 0, w, h),
                        intArrayOf(0, h / 2, w, h),
                    )
                    val candidates = regions.mapNotNull { r ->
                        Palette.from(bitmap).setRegion(r[0], r[1], r[2], r[3]).maximumColorCount(16)
                            .generate().swatches.maxByOrNull { it.population * (0.8f + it.hsl[1]) }
                    } + all.sortedByDescending { it.population * (0.8f + it.hsl[1]) }
                    val chosen = mutableListOf<Color>()
                    for (swatch in candidates) {
                        val color = Color(swatch.rgb)
                        if (chosen.none {
                            val dr = it.red - color.red
                            val dg = it.green - color.green
                            val db = it.blue - color.blue
                            dr * dr + dg * dg + db * db < 0.035f
                        }) chosen.add(color)
                        if (chosen.size == 5) break
                    }
                    chosen.toList()
                }
            }
            if (colors.isNotEmpty()) AmbientPaletteCache.put(key, colors)
            value = colors
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            value = emptyList()
        }
    }
    return remember(raw, surface, foreground, dark) {
        androidx.compose.runtime.derivedStateOf {
            raw.value.map { podiumInspiredArtworkTone(it, surface, foreground, dark) }
        }
    }
}
