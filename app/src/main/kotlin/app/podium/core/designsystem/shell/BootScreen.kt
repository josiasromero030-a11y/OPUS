package app.podium.core.designsystem.shell

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Movie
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.min

/** Reveal the menu only after the approved animation's last frame. */
@Stable
class BootReveal {
    var time by mutableFloatStateOf(0f)
        internal set
    var reveal by mutableFloatStateOf(0f)
        internal set
}

/** Byte-for-byte approved 600x756, 92-frame OPUS animation, 3700 ms. */
private const val BOOT_ASSET = "opus_vintage_boot.gif"
private const val BOOT_DURATION = 3700
private const val STILL_FRAME = 2600f

@Suppress("DEPRECATION")
@Composable
fun BootScreen(reveal: BootReveal, onChime: () -> Unit, onFinished: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val language = LocalAppLanguage.current
    val reduced = PodiumTheme.motion.reduced
    val chime by rememberUpdatedState(onChime)
    val finished by rememberUpdatedState(onFinished)
    var skip by remember { mutableStateOf(false) }
    var movie by remember { mutableStateOf<Movie?>(null) }
    InputTargetEffect(WheelContext.LIST_FOCUS) { input ->
        if (input is PodiumInput.Press || input is PodiumInput.Rotate) skip = true
        true
    }
    LaunchedEffect(skip) {
        if (!skip) {
            movie = withContext(Dispatchers.IO) {
                runCatching { context.assets.open(BOOT_ASSET).use { Movie.decodeStream(it) } }
                    .onFailure { android.util.Log.e("OpusVintageBoot", "Cannot decode approved animation", it) }
                    .getOrNull()
            }
            if (movie != null) {
                chime()
                if (reduced) {
                    reveal.time = STILL_FRAME
                    delay(500)
                } else {
                    animate(initialValue = 0f, targetValue = BOOT_DURATION.toFloat(), animationSpec = tween<Float>(BOOT_DURATION, easing = LinearEasing)) { value, _ ->
                        reveal.time = value.coerceAtMost((BOOT_DURATION - 1).toFloat())
                    }
                }
            }
        }
        animate(initialValue = reveal.reveal, targetValue = 1f, animationSpec = tween<Float>(if (reduced) 100 else 150, easing = LinearEasing)) { value, _ ->
            reveal.reveal = value
        }
        finished()
    }
    AndroidView(
        factory = { ctx ->
            // Movie uses a software canvas on API 24+, with a single native decoder.
            object : View(ctx) {
                init {
                    setLayerType(LAYER_TYPE_SOFTWARE, null)
                    isClickable = true
                }
                override fun onDraw(canvas: Canvas) {
                    canvas.drawColor(Color.BLACK)
                    val frame = movie
                    if (frame != null && frame.width() > 0 && frame.height() > 0) {
                        val scale = min(width.toFloat() / frame.width(), height.toFloat() / frame.height())
                        canvas.save()
                        canvas.translate((width - frame.width() * scale) / 2f, (height - frame.height() * scale) / 2f)
                        canvas.scale(scale, scale)
                        frame.setTime(reveal.time.toInt().coerceIn(0, (frame.duration() - 1).coerceAtLeast(0)))
                        frame.draw(canvas, 0f, 0f)
                        canvas.restore()
                    }
                    if (reveal.reveal < 1f && !reduced && !skip) postInvalidateOnAnimation()
                }
            }
        },
        update = { view ->
            // Invalidate once on decoding or on the reduced-motion still frame.
            @Suppress("UNUSED_EXPRESSION")
            movie
            @Suppress("UNUSED_EXPRESSION")
            if (reduced) reveal.time else Unit
            view.invalidate()
        },
        modifier = modifier.fillMaxSize()
            .graphicsLayer { alpha = 1f - reveal.reveal }
            .semantics { contentDescription = language.text("Starting Podium") },
    )
}
