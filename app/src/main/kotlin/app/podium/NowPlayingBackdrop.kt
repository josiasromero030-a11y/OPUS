package app.podium

import android.graphics.Bitmap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.podium.core.designsystem.artwork.LocalArtworkLoader
import app.podium.core.designsystem.artwork.rememberArtworkState
import app.podium.core.designsystem.theme.PodiumTheme
import app.podium.core.designsystem.tonal.AtmosphereField
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private const val PlaybackFieldVersion = 1
private data class PlaybackFieldKey(val loader: Any, val artworkUri: String, val version: Int)
private val fields = object : LinkedHashMap<PlaybackFieldKey, ImageBitmap>(32, .75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<PlaybackFieldKey, ImageBitmap>?) = size > 32
}
private val analysis = Dispatchers.Default.limitedParallelism(2)

/** The same rendered artwork and reveal state for every playback backdrop. */
internal data class PlaybackBackdropFrame(val image: ImageBitmap?, val opacity: Float)

@Composable
internal fun rememberPlaybackBackdrop(artworkUri: String?): PlaybackBackdropFrame {
    val loader = LocalArtworkLoader.current
    val fieldKey = artworkUri?.let { PlaybackFieldKey(loader, it, PlaybackFieldVersion) }
    val art = rememberArtworkState(artworkUri, 96.dp)
    return key(fieldKey) {
        val cached = synchronized(fields) { fields[fieldKey] }
        val frame by produceState(cached, art.bitmap) {
            val bitmap = art.bitmap ?: return@produceState
            if (fieldKey != null && value == null) {
                val analysed = withContext(analysis) { analysePlaybackField(bitmap.asAndroidBitmap()) }
                if (analysed != null) synchronized(fields) { fields[fieldKey] = analysed }
                value = analysed
            }
        }
        val alpha by animateFloatAsState(
            if (frame == null) 0f else 1f, tween(if (PodiumTheme.motion.reduced) 0 else 650), label = "playback field",
        )
        PlaybackBackdropFrame(frame, alpha)
    }
}

@Composable
internal fun NowPlayingBackdrop(artworkUri: String?, modifier: Modifier = Modifier, lyrics: Boolean = false) {
    NowPlayingBackdrop(rememberPlaybackBackdrop(artworkUri), modifier, lyrics)
}

@Composable
internal fun NowPlayingBackdrop(frame: PlaybackBackdropFrame, modifier: Modifier = Modifier, lyrics: Boolean = false) {
    Spacer(modifier.playbackBackdrop(frame, lyrics))
}

@Composable
internal fun Modifier.playbackBackdrop(frame: PlaybackBackdropFrame, lyrics: Boolean = false): Modifier {
    val field = frame.image
    val strength = frame.opacity
    val shade = animateFloatAsState(
        if (lyrics) 1f else 0f, tween(if (PodiumTheme.motion.reduced) 0 else 240), label = "lyrics shade",
    )
    return drawWithCache {
        if (size.width <= 0f || size.height <= 0f) return@drawWithCache onDrawBehind { }

        val neutral = ModernPalette.Neutral
        val fallback = Brush.linearGradient(listOf(neutral.top, neutral.side, neutral.bottom), Offset.Zero, Offset(size.width * .8f, size.height))
        val lower = Brush.radialGradient(
            listOf(neutral.bottom.copy(alpha = .66f), Color.Transparent),
            Offset(size.width, size.height * .82f), size.height * .9f,
        )
        val upper = Brush.radialGradient(
            listOf(neutral.top.copy(alpha = .60f), Color.Transparent),
            Offset(0f, size.height * .05f), size.height * .85f,
        )
        // A transparent first stop and a gentle lead-in leave the upper field intact.
        val shading = Brush.verticalGradient(
            .46f to Color.Transparent,
            .65f to Color.Black.copy(alpha = .05f),
            .82f to Color.Black.copy(alpha = .15f),
            1f to Color.Black.copy(alpha = .28f),
        )
        val extent = IntSize(size.width.roundToInt(), size.height.roundToInt())
        onDrawBehind {
            if (strength < 1f) {
                drawRect(fallback)
                drawRect(lower)
                drawRect(upper)
            }
            if (field != null && extent.width > 0 && extent.height > 0) {
                drawImage(field, dstSize = extent, alpha = strength, filterQuality = FilterQuality.Low)
            }
            val opacity = shade.value
            if (opacity > 0f) drawRect(shading, alpha = opacity)
        }
    }
}

internal fun analysePlaybackField(bitmap: Bitmap): ImageBitmap? {
    val scaled = Bitmap.createScaledBitmap(bitmap, 32, 32, true)
    val sample = if (scaled.config == Bitmap.Config.HARDWARE) scaled.copy(Bitmap.Config.ARGB_8888, false) else scaled
    try {
        val pixels = IntArray(32 * 32)
        sample.getPixels(pixels, 0, 32, 0, 0, 32, 32)
        if (pixels.none { it ushr 24 > 0 }) return null
        val rendered = AtmosphereField.renderPlayback(pixels, 32, 32)
        val side = AtmosphereField.PLAYBACK_SIZE
        return Bitmap.createBitmap(rendered, side, side, Bitmap.Config.ARGB_8888).asImageBitmap()
    } finally {
        if (sample !== scaled) sample.recycle()
        if (scaled !== bitmap) scaled.recycle()
    }
}
