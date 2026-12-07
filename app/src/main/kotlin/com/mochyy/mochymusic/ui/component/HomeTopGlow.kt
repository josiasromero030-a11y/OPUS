// HomeTopGlow.kt

package com.mochyy.mochymusic.ui.component

import com.mochyy.mochymusic.ui.theme.vintageCoverColors
import android.content.Context
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.LruCache
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.core.graphics.ColorUtils
import kotlin.math.roundToInt

private const val GlowPeakAlpha = 0.9f
// how far each corner's glow reaches sideways, so the two meet and blend across the middle
private const val GlowReachFraction = 0.95f
private const val GlowStopCount = 12
private val GlowStopPositions = FloatArray(GlowStopCount + 1) { it / GlowStopCount.toFloat() }

// the soft wash at the top of the listen now and hop in homes: the first cover tints the left corner, the second the right
@Composable
fun HomeTopGlow(
    coverUrls: List<String>,
    depth: Dp,
    visibility: () -> Float,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    // seeded from the cache so coming back to home shows the glow straight away instead of fading it in again
    val colors = remember { mutableStateOf(cachedGlowPair(coverUrls)) }
    LaunchedEffect(coverUrls) { colors.value = loadGlowPair(context, coverUrls) }

    // starts from clear, so the wash fades in once the covers are sampled and blends over when they change
    val left = animateColorAsState(colors.value?.first ?: Color.Transparent, tween(700), label = "homeGlowLeft")
    val right = animateColorAsState(colors.value?.second ?: Color.Transparent, tween(700), label = "homeGlowRight")
    val leftPaint = remember { Paint().apply { isDither = true } }
    val rightPaint = remember { Paint().apply { isDither = true } }

    Spacer(
        modifier = modifier
            // the scroll fade only moves this layer's alpha, so scrolling never redraws the wash
            .graphicsLayer {
                alpha = visibility().coerceIn(0f, 1f)
                compositingStrategy = CompositingStrategy.ModulateAlpha
            }
            .drawWithCache {
                val leftColor = left.value
                val rightColor = right.value
                val width = size.width
                val height = depth.toPx()
                if (width <= 0f || height <= 0f || (leftColor.alpha == 0f && rightColor.alpha == 0f)) {
                    return@drawWithCache onDrawBehind {}
                }
                leftPaint.shader = cornerGlow(leftColor, width * 0.08f, width, height)
                rightPaint.shader = cornerGlow(rightColor, width * 0.92f, width, height)
                // drawn past this spacer's own bottom when the section under it is short, so the fade never gets cut off
                onDrawBehind {
                    drawIntoCanvas { canvas ->
                        canvas.nativeCanvas.drawRect(0f, 0f, width, height, leftPaint)
                        canvas.nativeCanvas.drawRect(0f, 0f, width, height, rightPaint)
                    }
                }
            }
    )
}

// an oval glow hanging from the top edge, eased out to nothing by the bottom so there's no line where it ends
private fun cornerGlow(color: Color, centerX: Float, width: Float, height: Float): Shader {
    val rgb = color.copy(alpha = 1f).toArgb()
    val stops = IntArray(GlowStopCount + 1) { i ->
        val remaining = 1f - GlowStopPositions[i]
        val falloff = remaining * remaining * (3f - 2f * remaining)
        ColorUtils.setAlphaComponent(rgb, (color.alpha * GlowPeakAlpha * falloff * 255f).roundToInt())
    }
    return RadialGradient(centerX, 0f, height, stops, GlowStopPositions, Shader.TileMode.CLAMP).apply {
        setLocalMatrix(Matrix().apply { setScale(width * GlowReachFraction / height, 1f, centerX, 0f) })
    }
}

private fun glowPair(left: Color?, right: Color?): Pair<Color, Color>? = when {
    left != null -> left to (right ?: left)
    right != null -> right to right
    else -> null
}

private fun cachedGlowPair(urls: List<String>): Pair<Color, Color>? =
    glowPair(urls.getOrNull(0)?.let(HomeGlowColor::cached), urls.getOrNull(1)?.let(HomeGlowColor::cached))

private suspend fun loadGlowPair(context: Context, urls: List<String>): Pair<Color, Color>? =
    glowPair(urls.getOrNull(0)?.let { HomeGlowColor.load(context, it) }, urls.getOrNull(1)?.let { HomeGlowColor.load(context, it) })

// one dim colour per cover, sampled off the main thread from a tiny copy and kept so a cover is never sampled twice
private object HomeGlowColor {
    private val cache = LruCache<String, Int>(48)

    fun cached(url: String): Color? = cache.get(url)?.let { Color(it) }

    suspend fun load(context: Context, url: String): Color? =
        cached(url) ?: vintageCoverColors(context, url)?.side?.also { cache.put(url, it.toArgb()) }
}
