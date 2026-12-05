package app.podium.feature.nowplaying

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.podium.core.designsystem.theme.PodiumTheme
import app.podium.player.api.AudioPulse
import app.podium.player.api.PlaybackController
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sqrt
import kotlinx.coroutines.delay

private const val PauseMillis = 160f
private const val StepNanos = 16_000_000L

/** Frames are drawn only by the instrument, and only while its levels or cover hue are changing. */
@Composable
internal fun AudioSpectrum(
    controller: PlaybackController,
    pulse: AudioPulse,
    playing: Boolean,
    modifier: Modifier = Modifier,
    levels: SpectrumLevels? = null,
    ink: () -> Color = { Color(0xFFDFDDD7) },
) {
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
    val visible = lifecycle.isAtLeast(Lifecycle.State.RESUMED)
    val reduced = PodiumTheme.motion.reduced
    val bands = levels ?: remember { SpectrumLevels() }
    val revision = remember { mutableIntStateOf(0) }

    LaunchedEffect(controller, pulse, playing, visible, reduced, bands) {
        if (reduced || !visible) {
            if (bands.clear()) revision.intValue++
            return@LaunchedEffect
        }
        if (!playing && !bands.hasMotion) return@LaunchedEffect

        val subscription = if (playing) pulse.listenSpectrum() else null
        try {
            val start = withFrameNanos { it }
            var previous = start
            val resting = if (playing) null else bands.snapshot()
            var missingMillis = 0f
            while (true) {
                val now = withFrameNanos { it }
                val step = now - previous
                if (step < StepNanos) continue
                previous = now
                val elapsed = (now - start) / 1e6f
                val dt = (step / 1e6f).coerceAtMost(100f)
                if (playing) {
                    val position = controller.positionMs()
                    val hadMotion = bands.hasMotion
                    if (bands.read(pulse, position, dt)) {
                        if (hadMotion || bands.hasMotion) revision.intValue++
                        missingMillis = 0f
                    } else {
                        missingMillis += dt
                        if (missingMillis >= 40f && bands.release(dt)) revision.intValue++
                        if (!bands.hasMotion) delay(50)
                    }
                } else if (resting != null) {
                    bands.rest(resting, elapsed / PauseMillis)
                    revision.intValue++
                }
                if (!playing && elapsed >= PauseMillis) break
            }
        } finally {
            subscription?.close()
        }
    }

    androidx.compose.foundation.layout.Box(modifier.drawWithCache {
        val hue = ink()
        val top = lerp(Color(0xFF08090C), hue, .07f)
        val well = lerp(Color(0xFF0B0B10), hue, .16f)
        val body = Brush.verticalGradient(listOf(top, Color(0xFF101014), well))
        val bevel = Brush.verticalGradient(listOf(lerp(top, hue, .42f), lerp(well, hue, .21f)))
        val outer = CornerRadius(14.dp.toPx())
        val margin = 10.dp.toPx()
        val width = (size.width - margin * 2).coerceAtLeast(1f)
        val count = (width / 5.15.dp.toPx()).toInt().coerceIn(2, 90)
        val pitch = width / (count - 1)
        val stroke = minOf(2.25.dp.toPx(), pitch * .53f)
        val halfHeight = (size.height / 2f - 6.dp.toPx()).coerceAtLeast(0f)
        val middle = size.height / 2f
        val inset = .55.dp.toPx()
        val rimSize = Size((size.width - 2 * inset).coerceAtLeast(0f), (size.height - 2 * inset).coerceAtLeast(0f))
        val whiteCore = lerp(hue, Color.White, .34f)
        onDrawBehind {
            @Suppress("UNUSED_EXPRESSION")
            revision.intValue
            drawRoundRect(body, cornerRadius = outer)
            drawRoundRect(bevel, Offset(inset, inset), rimSize, outer, style = Stroke(1.1.dp.toPx()))
            for (i in 0 until count) {
                val x = margin + i * pitch
                val level = bands.at(i.toFloat() / (count - 1))
                val rise = level * halfHeight
                if (rise < .32.dp.toPx()) {
                    drawCircle(hue.copy(alpha = .53f), stroke * .44f, Offset(x, middle))
                } else {
                    val start = Offset(x, middle - rise)
                    val end = Offset(x, middle + rise)
                    drawLine(hue.copy(alpha = .08f * level), start, end, stroke * 3.15f, StrokeCap.Round)
                    drawLine(hue.copy(alpha = .24f * level), start, end, stroke * 1.8f, StrokeCap.Round)
                    drawLine(hue.copy(alpha = .63f + .36f * level), start, end, stroke, StrokeCap.Round)
                    drawLine(whiteCore.copy(alpha = .18f + .52f * level), start, end, stroke * .40f, StrokeCap.Round)
                }
            }
        }
    })
}

/** Draw-thread data uses a single invalidation counter; no per-bar Compose state or frame arrays. */
internal class SpectrumLevels {
    private val count = AudioPulse.SPECTRUM_BANDS
    private val current = FloatArray(57)
    private val fft = FloatArray(count)
    val hasMotion get() = current.any { it > 0f }

    fun snapshot() = current.copyOf()
    fun clear(): Boolean {
        val changed = hasMotion
        current.fill(0f)
        fft.fill(0f)
        return changed
    }
    fun rest(from: FloatArray, progress: Float) {
        val decay = (1f - progress.coerceIn(0f, 1f)).pow(2f)
        for (i in current.indices) current[i] = from[i] * decay
    }
    fun at(x: Float): Float {
        val position = x.coerceIn(0f, 1f) * current.lastIndex
        val left = position.toInt()
        val right = minOf(left + 1, current.lastIndex)
        return current[left] + (current[right] - current[left]) * (position - left)
    }
    fun read(pulse: AudioPulse, position: Long, dt: Float): Boolean {
        // No synthetic RMS hills, moving centre, or alternating phantom bands.
        if (!pulse.spectrumAt(position, fft)) return false
        project(dt)
        return true
    }
    fun release(dt: Float): Boolean {
        if (!hasMotion) return false
        fft.fill(0f)
        project(dt)
        return true
    }
    private fun project(dt: Float) {
        val attack = 1f - exp(-dt / 24f)
        val release = 1f - exp(-dt / 82f)
        for (i in current.indices) {
            // Preserve Vintage's centred instrument: low frequencies at the centre, highs
            // progressively outward. A stable frequency always lights the same bars.
            val distance = abs(2f * i / current.lastIndex - 1f)
            val band = distance * (count - 1)
            val left = band.toInt()
            val right = minOf(left + 1, count - 1)
            val a = fft[left].takeIf(Float::isFinite)?.coerceIn(0f, 1f) ?: 0f
            val b = fft[right].takeIf(Float::isFinite)?.coerceIn(0f, 1f) ?: 0f
            val amplitude = a + (b - a) * (band - left)
            val db = 20f * kotlin.math.log10(amplitude.coerceAtLeast(0.00001f))
            val target = ((db + 65f) / 55f).coerceIn(0f, 1f).pow(1.3f)
            val mix = if (target > current[i]) attack else release
            current[i] += (target - current[i]) * mix
            if (current[i] < .001f) current[i] = 0f
        }
    }
}
