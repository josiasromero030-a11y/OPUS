package com.mochyy.mochymusic.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.podium.NowPlayingBackdrop

@Composable
fun AlbumGradient(thumbnailUrl: String?, modifier: Modifier = Modifier) {
    if (thumbnailUrl.isNullOrBlank()) {
        Box(modifier.background(MaterialTheme.colorScheme.surface))
    } else {
        NowPlayingBackdrop(thumbnailUrl, modifier)
    }
}
