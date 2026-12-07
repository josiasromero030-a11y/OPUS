// DetailCoverBackground.kt

package com.mochyy.mochymusic.ui.component.detail

import com.mochyy.mochymusic.ui.theme.vintageCoverColors
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext

@Composable
fun DetailCoverBackground(
    thumbnailUrl: String?,
    modifier: Modifier = Modifier,
    onColorExtracted: (Color) -> Unit = {},
) {
    val context = LocalContext.current
    val backgroundColor = MaterialTheme.colorScheme.background
    var extractedColor by remember { mutableStateOf<Color?>(null) }

    LaunchedEffect(thumbnailUrl) {
        extractedColor = vintageCoverColors(context, thumbnailUrl)?.side
        extractedColor?.let(onColorExtracted)
    }

    val animatedColor by animateColorAsState(
        targetValue = extractedColor ?: backgroundColor,
        animationSpec = tween(durationMillis = 600),
        label = "DetailCoverBackgroundColor",
    )

    Box(
        modifier = modifier.background(
            Brush.verticalGradient(
                0f to animatedColor,
                0.35f to animatedColor.copy(alpha = 0.55f),
                0.65f to animatedColor.copy(alpha = 0.18f),
                1f to backgroundColor,
            )
        )
    )
}
