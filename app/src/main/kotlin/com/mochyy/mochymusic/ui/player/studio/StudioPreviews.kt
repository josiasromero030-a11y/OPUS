package com.mochyy.mochymusic.ui.player.studio

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.constants.DefaultPlayerCoverStyle
import com.mochyy.mochymusic.constants.PlayerBackgroundStyle
import com.mochyy.mochymusic.constants.PlayerBottomBarStyle
import com.mochyy.mochymusic.constants.PlayerCoverStyle
import com.mochyy.mochymusic.constants.PlayerCoverStyleKey
import com.mochyy.mochymusic.constants.FlagshipBackgroundStyleKey
import com.mochyy.mochymusic.constants.FlagshipBottomBarStyleKey
import com.mochyy.mochymusic.constants.FlagshipTransportLayout
import com.mochyy.mochymusic.constants.FlagshipTransportLayoutKey
import com.mochyy.mochymusic.ui.player.flagship.AmbientBackdrop
import com.mochyy.mochymusic.ui.player.flagship.FlagshipBottomBar
import com.mochyy.mochymusic.ui.player.flagship.FlagshipTransportRow
import com.mochyy.mochymusic.ui.player.flagship.FollowPicture
import com.mochyy.mochymusic.ui.player.flagship.rememberAmbientColors
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import com.mochyy.mochymusic.ui.player.PlayerProgressSlider
import com.mochyy.mochymusic.ui.player.SongInfoRow
import com.mochyy.mochymusic.ui.player.customize.DiscCoverStack
import com.mochyy.mochymusic.ui.player.customize.PlayerBackgroundPreview
import com.mochyy.mochymusic.ui.player.customize.coverArtBox
import com.mochyy.mochymusic.ui.player.customize.isDisc
import com.mochyy.mochymusic.ui.player.models.TrackInfo
import com.mochyy.mochymusic.ui.utils.resize
import com.mochyy.mochymusic.utils.rememberEnumPreference
import com.mochyy.mochymusic.ui.utils.stableStatusBars
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import com.mochyy.mochymusic.ui.player.ControlsDrawShift
import com.mochyy.mochymusic.ui.player.SeekBarLift
import com.mochyy.mochymusic.ui.player.flagship.FlagshipBarHeight
import com.mochyy.mochymusic.ui.player.flagship.flagshipBarFootprint
import com.mochyy.mochymusic.utils.rememberPreference

/** swallows every touch, so a preview shows its content without playing it */
internal fun Modifier.inert(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
    }
}

/** the cover as [style] draws it, filling its box: the same art the player shows */
@Composable
internal fun CoverArt(
    style: PlayerCoverStyle,
    trackInfo: TrackInfo,
    isPlaying: Boolean,
    queueIndex: Int,
    modifier: Modifier = Modifier,
    // the edge-to-edge cover fading its own bottom out, as the player does with blur off
    fadeBottom: Boolean = false,
) {
    if (style.isDisc) {
        DiscCoverStack(
            style = style,
            artworkUrl = trackInfo.thumbnailUrl,
            mediaId = trackInfo.mediaId,
            isPlaying = false,
            spinActive = false,
            editMode = true,
            modifier = modifier.fillMaxSize(),
        )
        return
    }
    val url = trackInfo.thumbnailUrl ?: return
    AsyncImage(
        model = ImageRequest.Builder(LocalContext.current)
            .data(url.resize(512, 512))
            .build(),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier
            .fillMaxSize()
            .then(if (style == PlayerCoverStyle.SQUARED) Modifier.clip(RoundedCornerShape(22.dp)) else Modifier)
            .then(if (fadeBottom) Modifier.bottomEdgeFade() else Modifier),
    )
}

// how much of the cover, from its bottom up, fades out without blur: the player's own share
private const val EdgeFadeShare = 0.3f

// the no-blur player's bottom fade, eased so it has no visible start or end; a card's picture holds still, so the layer is drawn once
private fun Modifier.bottomEdgeFade(): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithCache {
        val steps = 8
        val stops = Array(steps + 1) { i ->
            val t = i / steps.toFloat()
            val eased = t * t * (3f - 2f * t)
            t to Color.Black.copy(alpha = 1f - eased)
        }
        val mask = Brush.verticalGradient(*stops, startY = size.height * (1f - EdgeFadeShare), endY = size.height)
        onDrawWithContent {
            drawContent()
            drawRect(mask, blendMode = BlendMode.DstIn)
        }
    }

internal val OpusFooterActions = listOf(PlayerMenuAction.LYRICS, PlayerMenuAction.OUTPUT, PlayerMenuAction.QUEUE)

@Composable
internal fun OpusStudioPreview(modifier: Modifier = Modifier) {
    val connection = LocalPlayerConnection.current ?: return
    val track by connection.uiState.trackInfo.collectAsState()
    val transport by connection.uiState.transportState.collectAsState()
    val queue by connection.uiState.queueState.collectAsState()
    val coverStyle by rememberEnumPreference(PlayerCoverStyleKey, DefaultPlayerCoverStyle)
    val backgroundStyle by rememberEnumPreference(FlagshipBackgroundStyleKey, PlayerBackgroundStyle.AMBIENT)
    val barStyle by rememberEnumPreference(FlagshipBottomBarStyleKey, PlayerBottomBarStyle.STACK)
    val transportLayout by rememberEnumPreference(FlagshipTransportLayoutKey, FlagshipTransportLayout.SHUFFLE_REPEAT)
    val ambient = rememberAmbientColors()
    if (backgroundStyle == PlayerBackgroundStyle.AMBIENT) FollowPicture(ambient, track.thumbnailUrl)
    val statusTop = WindowInsets.stableStatusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val fontScale = LocalDensity.current.fontScale
    val showVolume = barStyle == PlayerBottomBarStyle.VOLUME

    BoxWithConstraints(modifier.fillMaxSize().inert()) {
        val footer = maxOf(navBottom, (maxHeight * 0.04f).coerceAtMost(24.dp))
        val portraitArt = coverStyle == PlayerCoverStyle.SQUARED && maxHeight >= maxWidth
        val cover = if (portraitArt) {
            com.mochyy.mochymusic.ui.player.opusPortraitCover(
                maxWidth, maxHeight, statusTop, footer + if (showVolume) 28.dp else 0.dp, fontScale,
            )
        } else coverArtBox(coverStyle, maxWidth, maxHeight, statusTop)

        if (backgroundStyle == PlayerBackgroundStyle.AMBIENT) {
            AmbientBackdrop(ambient, time = { 0f }, modifier = Modifier.fillMaxSize())
        } else {
            PlayerBackgroundPreview(
                style = backgroundStyle, thumbnailUrl = track.thumbnailUrl, width = maxWidth,
                height = maxHeight, animate = false, warp = false, modifier = Modifier.fillMaxSize(),
            )
        }
        Box(Modifier.offset(cover.x, cover.y).size(cover.width, cover.height)) {
            CoverArt(coverStyle, track, transport.isPlaying, queue.currentIndex, fadeBottom = coverStyle == PlayerCoverStyle.EDGE_TO_EDGE)
        }
        com.mochyy.mochymusic.ui.player.OpusNowPlayingChrome(onBack = {})
        val belowControls = 48.dp + if (showVolume) flagshipBarFootprint() else navBottom + 8.dp
        val offset = if (coverStyle == PlayerCoverStyle.EDGE_TO_EDGE) ControlsDrawShift else 0.dp
        val transportGap = (maxHeight * 0.19f - 37.dp - belowControls +
            com.mochyy.mochymusic.ui.player.TransportGapAboveRow + offset) / 2f
        val metadataGap = ((maxHeight - statusTop - footer - 596.dp) * 0.15f).coerceIn(12.dp, 36.dp)
        Column(
            modifier = if (portraitArt) Modifier.align(Alignment.TopCenter)
                .padding(top = cover.y + cover.height + 14.dp).widthIn(max = 408.dp).fillMaxWidth()
            else Modifier.align(Alignment.BottomCenter)
                .padding(bottom = belowControls + transportGap.coerceAtLeast(0.dp)).widthIn(max = 600.dp).fillMaxWidth(),
        ) {
            if (portraitArt) {
                com.mochyy.mochymusic.ui.player.OpusPlaybackInfo(Modifier.align(Alignment.CenterHorizontally).padding(horizontal = 16.dp))
                Spacer(Modifier.height(metadataGap))
            } else Spacer(Modifier.height(20.dp))
            SongInfoRow(onSongMenu = {})
            Spacer(Modifier.height(16.dp))
            Box(Modifier.offset(y = -SeekBarLift)) { PlayerProgressSlider(preferTimeRemaining = true) }
            Spacer(Modifier.height((transportGap - SeekBarLift - offset).coerceAtLeast(0.dp)))
            FlagshipTransportRow(layout = transportLayout)
        }
        if (showVolume) {
            FlagshipBottomBar(
                isActive = { false }, onAction = {}, preview = true, showPageButtons = false,
                modifier = Modifier.align(Alignment.BottomCenter)
                    .padding(bottom = footer + 48.dp).padding(horizontal = 26.dp),
            )
        }
        com.mochyy.mochymusic.ui.player.OpusPlayerFooter(
            Modifier.align(Alignment.BottomCenter).padding(bottom = footer),
            onAction = {},
        )
    }
}
