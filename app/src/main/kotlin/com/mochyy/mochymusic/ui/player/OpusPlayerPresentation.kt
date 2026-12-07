package com.mochyy.mochymusic.ui.player

import androidx.compose.runtime.remember
import com.mochyy.mochymusic.ui.theme.lightArtworkTint
import com.mochyy.mochymusic.ui.theme.LocalOpusDarkTheme
import com.mochyy.mochymusic.ui.theme.opusColor
import com.mochyy.mochymusic.ui.theme.OpusForeground
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.sp
import com.mochyy.mochymusic.ui.player.customize.CoverArtBox
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import com.mochyy.mochymusic.LocalPlayerConnection
import coil3.compose.AsyncImage
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.eq.EqPresets
import com.mochyy.mochymusic.playback.audio.pass.AudioPass
import com.mochyy.mochymusic.ui.screens.equalizer.builtInPresetName
import com.mochyy.mochymusic.ui.theme.OpusAccentForeground
import com.mochyy.mochymusic.ui.player.models.TrackInfo
import com.mochyy.mochymusic.ui.theme.rememberCoverThemeColor
import com.mochyy.mochymusic.ui.utils.stableStatusBarsPadding

@Composable
internal fun opusTrackGradient(artwork: String?): Brush {
    val artworkTone by rememberCoverThemeColor(artwork)
    val dark = LocalOpusDarkTheme.current
    val base = opusColor(Color(0xFF141315), Color(0xFFF8FAFE))
    val tint = if (dark) artworkTone else artworkTone?.let { lightArtworkTint(it, base) }
    val tone by androidx.compose.runtime.key(dark) {
        animateColorAsState(
            targetValue = tint ?: opusColor(Color(0xFF282729), base),
            animationSpec = tween(520),
            label = "trackBackdrop",
        )
    }
    return remember(tone, base) {
        Brush.verticalGradient(
            0f to tone,
            0.63f to androidx.compose.ui.graphics.lerp(tone, base, 0.48f),
            1f to base,
        )
    }
}

@Composable
internal fun OpusPlayerHeading(title: String, onBack: () -> Unit, subtitle: String = "", modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .stableStatusBarsPadding()
            .padding(horizontal = 9.dp)
            .heightIn(min = 48.dp),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.align(Alignment.Center).padding(horizontal = 48.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = OpusForeground,
                textAlign = TextAlign.Center,
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = OpusForeground.copy(alpha = 0.75f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        OpusPlayerAction(
            icon = R.drawable.podium_chevron_left,
            label = stringResource(R.string.back_button_desc),
            onClick = onBack,
            modifier = Modifier.align(Alignment.CenterStart),
        )
    }
}

@Composable
internal fun OpusPlayerAction(
    icon: Int,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    filled: Boolean = true,
    iconSize: Dp = 19.dp,
) {
    IconButton(onClick = onClick, modifier = modifier) {
        Icon(
            painter = painterResource(icon),
            contentDescription = label,
            tint = if (active) OpusAccentForeground else OpusForeground,
            modifier = Modifier
                .background(if (filled) OpusForeground.copy(alpha = 0.15f) else Color.Transparent, CircleShape)
                .padding(if (filled) 8.dp else 0.dp)
                .size(iconSize),
        )
    }
}

@Composable
internal fun OpusLyricsHeader(
    track: TrackInfo,
    onBack: () -> Unit,
    actions: @Composable () -> Unit,
) {
    Box(Modifier.fillMaxWidth().stableStatusBarsPadding()) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 56.dp).padding(top = 48.dp),
        ) {
            AsyncImage(
                model = track.thumbnailUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(64.dp).clip(RoundedCornerShape(8.dp)),
            )
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = OpusForeground,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 6.dp),
            )
            Text(
                text = track.artist,
                style = MaterialTheme.typography.bodyMedium,
                color = OpusForeground.copy(alpha = 0.76f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) { actions() }
        }
        OpusPlayerAction(
            icon = R.drawable.podium_chevron_left,
            label = stringResource(R.string.back_button_desc),
            onClick = onBack,
            modifier = Modifier.align(Alignment.TopStart).padding(start = 9.dp),
        )
    }
}

/** Geometry from PODIUM ModernPlayer, shared by the morphing art and the controls below it. */
internal fun opusPortraitCover(
    width: Dp, height: Dp, statusTop: Dp, footer: Dp, fontScale: Float,
): CoverArtBox {
    val header = statusTop + 48.dp
    val playerHeight = (height - header - footer - 48.dp).coerceAtLeast(0.dp)
    val reserve = (215 + 60 * fontScale.coerceAtLeast(1f)).dp
    val idealArt = (width - 48.dp).coerceIn(1.dp, 360.dp)
    val compactSpace = ((playerHeight - 440.dp) * 0.2f).coerceIn(8.dp, 68.dp)
    val referenceSpace = height * (265f / 1536f) - header
    val spareSpace = (playerHeight - reserve - idealArt).coerceAtLeast(8.dp)
    val topSpace = maxOf(compactSpace, referenceSpace.coerceAtMost(spareSpace))
    val art = minOf(idealArt, playerHeight - reserve - topSpace).coerceAtLeast(1.dp)
    return CoverArtBox((width - art) / 2, header + topSpace, art, art)
}

@Composable
internal fun OpusNowPlayingChrome(onBack: () -> Unit) {
    val connection = LocalPlayerConnection.current ?: return
    val queue by connection.queueSnapshot.collectAsState()
    val track by connection.uiState.trackInfo.collectAsState()
    val nowPlaying = stringResource(R.string.opus_now_playing)
    OpusPlayerHeading(
        title = nowPlaying,
        subtitle = queue.title.takeUnless { it.isBlank() || it == nowPlaying } ?: track.album,
        onBack = onBack,
    )
}

@Composable
internal fun OpusPlayerFooter(
    modifier: Modifier = Modifier,
    onAction: (com.mochyy.mochymusic.ui.player.studio.PlayerMenuAction) -> Unit,
) {
    Row(
        modifier = modifier.widthIn(max = 600.dp).fillMaxWidth()
            .padding(horizontal = com.mochyy.mochymusic.constants.PlayerHorizontalPadding),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceEvenly,
    ) {
        for (action in com.mochyy.mochymusic.ui.player.studio.OpusFooterActions) {
            OpusPlayerAction(
                icon = action.icon, label = stringResource(action.labelRes),
                onClick = { onAction(action) }, filled = false, iconSize = 25.dp,
            )
        }
    }
}

@Composable
internal fun OpusPlaybackInfo(modifier: Modifier = Modifier) {
    val connection = LocalPlayerConnection.current ?: return
    val queue by connection.queueSnapshot.collectAsState()
    val metadata by connection.mediaMetadata.collectAsState()
    val position = if (queue.currentIndex in queue.items.indices) {
        stringResource(R.string.opus_queue_position, queue.currentIndex + 1, queue.items.size)
    } else null
    val origin = metadata?.let {
        val local = it.localUri != null
        (if (local) R.drawable.podium_note else R.drawable.podium_radio) to
            stringResource(if (local) R.string.opus_source_local else R.string.opus_source_online)
    }
    val audioLab = connection.service.audioLab
    val eq by audioLab.eq.collectAsState()
    val presets by audioLab.presets.collectAsState()
    val songPreset by audioLab.songPreset.collectAsState()
    val passStatus by connection.service.audioPass.status.collectAsState()
    val presetName = songPreset?.name ?: eq.presetId?.let { id ->
        EqPresets.BuiltIn.firstOrNull { it.id == id }?.let { builtInPresetName(it) }
            ?: presets.firstOrNull { it.id == id }?.name
    }
    val eqStatus = when {
        passStatus is AudioPass.Status.Playing -> stringResource(R.string.opus_eq_bypassed)
        !connection.service.equalizerService.isEnabled() -> stringResource(R.string.opus_eq_off)
        presetName != null -> stringResource(R.string.opus_eq_with_preset, presetName)
        else -> stringResource(R.string.opus_eq_on)
    }
    val parts = listOfNotNull(position?.let { R.drawable.podium_queue to it }, origin, R.drawable.podium_equalizer to eqStatus)
    val ink = OpusForeground.copy(alpha = 0.8f)
    Layout(
        modifier = modifier.background(OpusForeground.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
            .padding(horizontal = 9.dp, vertical = 5.dp),
        content = {
            parts.forEachIndexed { index, (icon, label) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (index > 0) {
                        Spacer(Modifier.padding(horizontal = 6.dp).width(1.dp).height(12.dp).background(ink.copy(alpha = 0.28f)))
                    }
                    Icon(painterResource(icon), contentDescription = null, tint = ink, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(label, fontSize = 12.sp, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        },
    ) { groups, constraints ->
        val widths = groups.map { it.maxIntrinsicWidth(constraints.maxHeight) }
        val fits = widths.sum() <= constraints.maxWidth
        var remaining = constraints.maxWidth
        val placeables = groups.mapIndexed { index, group ->
            val limit = if (fits) widths[index] else remaining / (groups.size - index)
            group.measure(Constraints(maxWidth = limit, maxHeight = constraints.maxHeight)).also { remaining -= it.width }
        }
        val height = placeables.maxOf { it.height }
        layout(placeables.sumOf { it.width }, height) {
            var x = 0
            for (element in placeables) {
                element.placeRelative(x, (height - element.height) / 2)
                x += element.width
            }
        }
    }
}
