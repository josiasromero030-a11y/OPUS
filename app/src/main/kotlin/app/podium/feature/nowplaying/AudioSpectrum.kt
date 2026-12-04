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

private const val PauseMillis = 800f
private const val StepNanos = 31_000_000L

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
                        if (missingMillis >= 120f && bands.release(dt)) revision.intValue++
                        if (!bands.hasMotion) delay(120)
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
    private val target = FloatArray(current.size)
    private val frequencyDistance = FloatArray(count) { (it / (count - 1f)).pow(.78f) }
    private var recentPeak = .15f
    private val fft = FloatArray(count)
    private val baseline = FloatArray(count)
    private val rms = FloatArray(3)
    val hasMotion get() = current.any { it > 0f }

    fun snapshot() = current.copyOf()

    fun clear(): Boolean {
        val changed = hasMotion
        current.fill(0f)
        baseline.fill(0f)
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
        val fraction = position - left
        val smooth = fraction * fraction * (3f - 2f * fraction)
        return current[left] + (current[right] - current[left]) * smooth
    }

    fun read(pulse: AudioPulse, position: Long, dt: Float): Boolean {
        if (!pulse.spectrumAt(position, fft)) {
            if (!pulse.levelsAt(position, rms)) return false
            val low = rms[AudioPulse.LOW]
            val high = rms[AudioPulse.HIGH]
            val whole = rms[AudioPulse.WHOLE]
            val mid = sqrt((whole * whole - low * low - high * high).coerceAtLeast(0f))
            for (i in fft.indices) {
                val band = i / fft.lastIndex.toFloat()
                fft[i] = low * hill(band, .11f, .19f) + mid * hill(band, .48f, .23f) + high * hill(band, .81f, .20f)
            }
        }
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
        target.fill(0f)
        val peak = fft.maxOrNull()?.coerceIn(0f, 1f) ?: 0f
        recentPeak = maxOf(peak, recentPeak * exp(-dt / 1450f))
        val gain = (.18f / recentPeak.coerceAtLeast(.045f)).pow(.22f).coerceIn(.72f, 1.35f)
        val followEnvelope = 1f - exp(-dt / 210f)
        for (i in fft.indices) {
            val measured = fft[i].takeIf(Float::isFinite)?.coerceIn(0f, 1f) ?: 0f
            val onset = (measured - baseline[i]).coerceAtLeast(0f)
            baseline[i] += (measured - baseline[i]) * followEnvelope
            fft[i] = (measured + .55f * onset).coerceAtMost(1f)
        }
        var lowLeft = 0f
        var lowRight = 0f
        for (i in 0..6) {
            if (i % 4 < 2) lowLeft = maxOf(lowLeft, fft[i])
            else lowRight = maxOf(lowRight, fft[i])
        }

        // Bass anchors the centre. Its balance shifts with the signal, and higher bands occupy
        // alternating groups to either side, at unequal distances and with a softer opposite lobe.
        val balance = (lowRight - lowLeft) / (lowRight + lowLeft + .05f)
        val center = .5f + .055f * balance
        stamp(center, .087f, response(maxOf(maxOf(lowLeft, lowRight) * .72f, peak * .11f), gain))
        for (i in fft.indices) {
            val band = fft[i]
            if (band <= .001f) continue
            val distance = frequencyDistance[i]
            val left = i % 4 < 2
            val height = response(band, gain) * (1f - .35f * distance)
            val width = .033f + .032f * (1f - distance) + .023f * height
            val major = if (left) center - .46f * distance else center + .43f * distance
            val minor = if (left) center + .39f * distance else center - .41f * distance
            stamp(major, width, height)
            stamp(minor, width * .86f, height * (if (i < 7) .62f else .27f))
        }

        val attack = 1f - exp(-dt / 54f)
        val release = 1f - exp(-dt / 164f)
        for (i in current.indices) {
            val mix = if (target[i] > current[i]) attack else release
            current[i] += (target[i] - current[i]) * mix
            if (current[i] < .0005f) current[i] = 0f
        }
    }

    private fun response(value: Float, gain: Float): Float =
        1f - exp(-5.2f * (value * gain - .001f).coerceAtLeast(0f).pow(.72f))

    private fun stamp(center: Float, width: Float, level: Float) {
        if (level <= 0f) return
        val last = target.lastIndex
        val from = ((center - width) * last).toInt().coerceAtLeast(0)
        val to = ((center + width) * last).toInt().coerceAtMost(last)
        for (i in from..to) {
            val height = level * hill(i / last.toFloat(), center, width)
            target[i] = maxOf(target[i], height)
        }
    }

    private fun hill(x: Float, peak: Float, width: Float): Float {
        val t = (1f - abs(x - peak) / width).coerceAtLeast(0f)
        return t * t * (3f - 2f * t)
    }
}
