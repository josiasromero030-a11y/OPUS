package app.podium.core.designsystem.shell

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Movie
import android.os.SystemClock
import android.view.View
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.viewinterop.AndroidView
import app.podium.core.designsystem.i18n.LocalAppLanguage
import app.podium.core.designsystem.theme.PodiumTheme
import app.podium.core.interaction.InputTargetEffect
import app.podium.core.interaction.PodiumInput
import app.podium.core.interaction.WheelContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.min

@Stable
class BootReveal {
    var menuReady by mutableStateOf(false)
        internal set
    var reveal by mutableFloatStateOf(0f)
        internal set
}

private const val BOOT_ASSET = "opus_vintage_boot.gif"
private const val BOOT_DURATION = 3700

// Delays from the verified 92-frame GIF. The last frame starts at 3500 ms.
internal fun vintageBootFrameEnds(): IntArray {
    var time = 0
    return IntArray(92) { frame ->
        time += when (frame) {
            0 -> 170
            78 -> 370
            91 -> 200
            else -> if (frame % 3 == (if (frame < 78) 0 else 2)) 40 else 30
        }
        time
    }
}

@Suppress("DEPRECATION")
@Composable
fun BootScreen(
    reveal: BootReveal,
    prepareChime: suspend () -> Boolean,
    onChime: () -> Unit,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val language = LocalAppLanguage.current
    val reduced = PodiumTheme.motion.reduced
    val chime by rememberUpdatedState(onChime)
    val finished by rememberUpdatedState(onFinished)
    var skip by remember { mutableStateOf(false) }
    var playback by remember { mutableStateOf<BootPlayback?>(null) }
    InputTargetEffect(WheelContext.LIST_FOCUS) { input ->
        if (input is PodiumInput.Press || input is PodiumInput.Rotate) skip = true
        true
    }
    LaunchedEffect(skip) {
        if (!skip) {
            coroutineScope {
                // Prepare alongside GIF decoding. Bound only a stalled media service; start the
                // recording from the first drawn frame, including on a cold start.
                val audible = async { withTimeoutOrNull(2_000) { prepareChime() } == true }
                val movie = withContext(Dispatchers.IO) {
                    try {
                        context.assets.open(BOOT_ASSET).use(Movie::decodeStream)
                    } catch (failure: java.io.IOException) {
                        android.util.Log.e("OpusVintageBoot", "Cannot decode approved animation", failure)
                        null
                    }
                }
                if (movie != null && movie.duration() > 0) {
                    val clip = BootPlayback(movie, reduced, if (audible.await()) ({ chime() }) else null)
                    playback = clip
                    clip.complete.await()
                } else {
                    audible.cancel()
                }
            }
        } else {
            playback?.stopped = true
        }
        reveal.menuReady = true
        // Keep the last frame visible until the first menu layout can be drawn.
        withFrameNanos { }
        animate(initialValue = reveal.reveal, targetValue = 1f,
            animationSpec = tween<Float>(if (reduced) 100 else 150, easing = LinearEasing)) { value, _ ->
            reveal.reveal = value
        }
        finished()
    }
    AndroidView(
        factory = ::BootView,
        update = { view -> view.show(playback) },
        modifier = modifier.fillMaxSize()
            .graphicsLayer { alpha = 1f - reveal.reveal }
            .semantics { contentDescription = language.text("Starting Podium") },
    )
}

@Suppress("DEPRECATION")
private class BootPlayback(val movie: Movie, val reduced: Boolean, val chime: (() -> Unit)?) {
    val complete = CompletableDeferred<Unit>()
    var started = -1L
    var stopped = false
    val frameEnds = vintageBootFrameEnds()
}

@Suppress("DEPRECATION")
private class BootView(context: Context) : View(context) {
    private var playback: BootPlayback? = null

    init {
        setLayerType(LAYER_TYPE_SOFTWARE, null)
        isClickable = true
    }

    fun show(clip: BootPlayback?) {
        if (playback !== clip) {
            playback = clip
            invalidate()
        }
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(Color.BLACK)
        val clip = playback ?: return
        val movie = clip.movie
        if (width <= 0 || height <= 0 || movie.width() <= 0 || movie.height() <= 0) {
            if (movie.width() <= 0 || movie.height() <= 0) clip.complete.complete(Unit)
            return
        }
        val now = SystemClock.uptimeMillis()
        val firstFrame = clip.started < 0
        if (firstFrame && clip.stopped) return
        val elapsed = if (firstFrame) 0 else (now - clip.started).coerceAtMost(BOOT_DURATION.toLong()).toInt()
        val time = if (clip.reduced) BOOT_DURATION - 1 else elapsed.coerceAtMost(BOOT_DURATION - 1)
        val scale = min(width.toFloat() / movie.width(), height.toFloat() / movie.height())
        canvas.save()
        canvas.translate((width - movie.width() * scale) / 2f, (height - movie.height() * scale) / 2f)
        canvas.scale(scale, scale)
        movie.setTime(time.coerceAtMost(movie.duration() - 1))
        movie.draw(canvas, 0f, 0f)
        canvas.restore()
        if (firstFrame) {
            // Movie can rasterize lazily here. Start the sound and clock after that first draw.
            clip.started = SystemClock.uptimeMillis()
            clip.chime?.invoke()
        }

        if (clip.stopped || clip.complete.isCompleted) return
        val end = if (clip.reduced) 500 else BOOT_DURATION
        if (elapsed >= end) {
            // Complete outside of the platform draw callback before changing Compose state.
            post { clip.complete.complete(Unit) }
        } else {
            val next = if (clip.reduced) end else clip.frameEnds.first { it > elapsed }
            postInvalidateDelayed((clip.started + next - SystemClock.uptimeMillis()).coerceAtLeast(0L))
        }
    }
}
