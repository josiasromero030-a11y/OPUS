// SharePalette.kt
//
// The cover's colours, which the backgrounds, the card and the line picker are all tinted with.

package com.mochyy.mochymusic.ui.player.share

import com.mochyy.mochymusic.ui.theme.vintageCoverColors
import android.content.Context
import androidx.compose.ui.graphics.Color

/**
 * The cover's colours, strongest first, each pulled into a range where white text reads well on
 * it. Never empty once it returns: a cover that won't load gives a pair of greys.
 */
internal suspend fun coverPalette(context: Context, thumbnailUrl: String?): List<Color> =
    vintageCoverColors(context, thumbnailUrl)?.let { listOf(it.side, it.top, it.bottom) }
        ?: listOf(Color(0xFF3A3A3C), Color(0xFF242426))
