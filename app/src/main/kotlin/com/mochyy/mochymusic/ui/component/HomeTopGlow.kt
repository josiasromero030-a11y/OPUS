package com.mochyy.mochymusic.ui.component

import android.graphics.Matrix
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import app.podium.NowPlayingBackdrop
import app.podium.rememberPlaybackBackdrop

/** The existing corner masks place the two rendered covers behind the Home shortcuts. */
@Composable
fun HomeTopGlow(
    coverUrls: List<String>,
    depth: Dp,
    visibility: () -> Float,
    modifier: Modifier = Modifier,
) {
    val left = coverUrls.getOrNull(0)
    val right = coverUrls.getOrNull(1) ?: left
    Box(modifier) {
        HomeCoverGlow(left, 0.08f, depth, visibility)
        HomeCoverGlow(right, 0.92f, depth, visibility)
    }
}

@Composable
private fun HomeCoverGlow(url: String?, center: Float, depth: Dp, visibility: () -> Float) {
    if (url == null) return
    val frame = rememberPlaybackBackdrop(url)
    if (frame.image == null) return
    NowPlayingBackdrop(
        frame,
        Modifier.fillMaxWidth().height(depth)
            .graphicsLayer {
                alpha = visibility().coerceIn(0f, 1f)
                compositingStrategy = CompositingStrategy.Offscreen
            }
            .drawWithCache {
                if (size.width <= 0f || size.height <= 0f) return@drawWithCache onDrawWithContent {}
                val x = size.width * center
                val mask = ShaderBrush(
                    RadialGradient(x, 0f, size.height, GlowStops, GlowPositions, Shader.TileMode.CLAMP).apply {
                        setLocalMatrix(Matrix().apply { setScale(size.width * 0.95f / size.height, 1f, x, 0f) })
                    },
                )
                onDrawWithContent {
                    drawContent()
                    drawRect(mask, blendMode = BlendMode.DstIn)
                }
            },
    )
}

private val GlowPositions = FloatArray(13) { it / 12f }
private val GlowStops = IntArray(GlowPositions.size) { index ->
    val remaining = 1f - GlowPositions[index]
    (remaining * remaining * remaining * 0.9f * 255f).toInt() shl 24
}
