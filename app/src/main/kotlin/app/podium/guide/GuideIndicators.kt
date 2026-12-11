package app.podium.guide

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.podium.core.designsystem.shell.ShellSurface
import app.podium.stickers.StickerPlacement
import androidx.compose.ui.graphics.Color
import app.podium.core.designsystem.theme.PodiumTheme
import app.podium.core.interaction.HapticEngine
import app.podium.core.interaction.HapticProfile
import com.mochyy.mochymusic.ui.utils.AppMotion
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
internal fun rememberGuideIndicatorPhase(
    step: GuideStep?,
    active: Boolean,
    haptics: HapticEngine,
    profile: HapticProfile,
): State<Float> {
    val phase = remember(step) { Animatable(0f) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val reduced = PodiumTheme.motion.reduced || AppMotion.durationScale.scaleFactor == 0f
    LaunchedEffect(step, lifecycle, reduced, active, haptics, profile) {
        phase.snapTo(0f)
        if (!active || step?.isCheckpoint != true || reduced) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val halfPulse = tween<Float>(1_250, easing = LinearEasing)
            phase.snapTo(0f)
            while (AppMotion.durationScale.scaleFactor > 0f) {
                phase.animateTo(.5f, halfPulse)
                if (AppMotion.durationScale.scaleFactor == 0f) break
                val stopPulse = haptics.guidePulse(profile)
                try {
                    phase.animateTo(1f, halfPulse)
                } finally {
                    stopPulse?.invoke()
                }
                phase.snapTo(0f)
            }
        }
    }
    return phase.asState()
}

private fun glowStrength(phase: Float): Float =
    (0.5 - 0.5 * cos(phase * 2 * PI)).toFloat()

private fun DrawScope.pulseCircle(position: Offset, radius: Float, phase: Float) {
    val level = glowStrength(phase)
    drawCircle(GuideAccent.copy(alpha = 0.20f + 0.32f * level), radius, position, style = Stroke(7.dp.toPx()))
    drawCircle(GuideAccent.copy(alpha = 0.87f + 0.13f * level), radius, position, style = Stroke(2.dp.toPx()))
}

internal fun Modifier.guideWheelHighlight(
    step: GuideStep?,
    phase: State<Float>,
    demonstrate: Boolean = false,
): Modifier = when (step) {
    GuideStep.TURN, GuideStep.CENTER, GuideStep.MENU, GuideStep.PLAY, GuideStep.CONTEXT,
    GuideStep.DISPLAY_OFF, GuideStep.DESIGN -> drawWithContent {
        drawContent()
        val diameter = size.minDimension
        val time = phase.value
        val middle = diameter * 0.345f
        when (step) {
            GuideStep.CENTER, GuideStep.CONTEXT, GuideStep.DESIGN -> pulseCircle(center, diameter * 0.19f + 1.dp.toPx(), time)
            GuideStep.PLAY -> {
                pulseCircle(center.copy(x = center.x - middle), 17.dp.toPx(), time)
                pulseCircle(center.copy(x = center.x + middle), 17.dp.toPx(), time)
                pulseCircle(center.copy(y = center.y + middle), 17.dp.toPx(), time)
            }
            GuideStep.DISPLAY_OFF -> pulseCircle(center.copy(y = center.y + middle), 17.dp.toPx(), time)
            else -> {
                val inset = 7.dp.toPx()
                val topLeft = Offset(inset, inset)
                val area = Size(size.width - inset * 2, size.height - inset * 2)
                val menu = step == GuideStep.MENU
                val start = if (menu) 239f else 208f
                val sweep = if (menu) 62f else 125f
                val glow = glowStrength(time)
                drawArc(GuideAccent.copy(alpha = 0.20f + 0.32f * glow), start, sweep, false, topLeft, area, style = Stroke(7.dp.toPx()))
                drawArc(GuideAccent.copy(alpha = 0.87f + 0.13f * glow), start, sweep, false, topLeft, area, style = Stroke(2.dp.toPx()))
            }
        }
        if (demonstrate) {
            val point = when (step) {
                GuideStep.TURN -> {
                    val angle = (208f + 125f * time) * PI / 180f
                    val r = diameter / 2f - 12.dp.toPx()
                    center + Offset((cos(angle) * r).toFloat(), (sin(angle) * r).toFloat())
                }
                GuideStep.MENU -> center.copy(y = center.y - middle)
                GuideStep.PLAY -> when {
                    time < .34f -> center.copy(y = center.y + middle)
                    time < .67f -> center.copy(x = center.x + middle)
                    else -> center.copy(x = center.x - middle)
                }
                GuideStep.DISPLAY_OFF -> center.copy(y = center.y + middle)
                else -> center
            }
            val taps = if (step == GuideStep.CONTEXT) (time * 2f) % 1f else time
            val held = step == GuideStep.DISPLAY_OFF || (step == GuideStep.MENU && time >= .5f)
            pointerCue(point, taps, held)
        }
    }
    else -> this
}

internal fun Modifier.guideControlHighlight(
    show: Boolean,
    round: Boolean,
    phase: State<Float>,
    demonstrate: Boolean = false,
): Modifier =
    if (!show) this else drawWithContent {
        drawContent()
        if (round) pulseCircle(center, size.minDimension * 0.41f, phase.value)
        else {
            val radius = CornerRadius(size.height / 2)
            val level = glowStrength(phase.value)
            drawRoundRect(GuideAccent.copy(alpha = 0.20f + 0.32f * level), cornerRadius = radius, style = Stroke(7.dp.toPx()))
            drawRoundRect(GuideAccent.copy(alpha = 0.87f + 0.13f * level), cornerRadius = radius, style = Stroke(2.dp.toPx()))
        }
        if (demonstrate) pointerCue(
            if (round) center else center.copy(x = size.width * (.3f + .4f * phase.value)),
            phase.value,
        )
    }

private fun DrawScope.pointerCue(at: Offset, phase: Float, held: Boolean = false) {
    val strength = if (held) .75f + .25f * phase else 1f - .52f * phase
    drawCircle(GuideAccent.copy(alpha = strength), 7.dp.toPx(), at)
    drawCircle(Color.White.copy(alpha = strength), 3.5.dp.toPx(), at)
    drawCircle(GuideAccent.copy(alpha = .72f * strength), (8 + 8 * phase).dp.toPx(), at, style = Stroke(2.dp.toPx()))
}

internal fun Modifier.guideStickerCue(sticker: StickerPlacement, surface: ShellSurface, phase: State<Float>): Modifier = drawWithContent {
    drawContent()
    val face = surface.geometry(frozen = false)?.size ?: return@drawWithContent
    val time = phase.value
    val origin = Offset(sticker.x * face.width, sticker.y * face.height)
    val target = origin + Offset(10.dp.toPx(), 24.dp.toPx())
    drawLine(GuideAccent.copy(alpha = .65f), origin, target, 2.dp.toPx())
    val finger = origin + (target - origin) * time
    pointerCue(finger, time, held = true)
    if (time > .5f) pointerCue(finger + Offset((15 + 11 * time).dp.toPx(), -12.dp.toPx()), time, held = true)
}

/** Place both fingers on a free strip of the measured case beside the wheel. */
internal fun Modifier.guidePinchHighlight(surface: ShellSurface, phase: State<Float>): Modifier = drawWithContent {
    drawContent()
    val wheel = surface.partBounds(ShellSurface.Part.WHEEL) ?: return@drawWithContent
    val obstacles = surface.geometry(frozen = false)?.obstacles.orEmpty().map { it.inflate(8.dp.toPx()) }
    val radius = 7.dp.toPx()
    val halfTravel = 32.dp.toPx()
    val middleSeparation = 8.dp.toPx()
    val y = wheel.center.y
    val columns = listOf(wheel.left - 17.dp.toPx(), wheel.right + 17.dp.toPx())
    val x = columns.firstOrNull { x ->
        x in radius..size.width - radius &&
            y - halfTravel >= radius && y + halfTravel <= size.height - radius &&
            obstacles.none { x in it.left..it.right && y + halfTravel >= it.top && y - halfTravel <= it.bottom }
    } ?: return@drawWithContent
    val time = phase.value
    val approach = (time / 0.80f).coerceIn(0f, 1f)
    val eased = (0.5 - 0.5 * cos(approach * PI)).toFloat()
    val signal = sin(PI * time.toDouble()).toFloat().coerceAtLeast(0f)
    for (sign in listOf(-1, 1)) {
        val origin = Offset(x, y + sign * halfTravel)
        val target = Offset(x, y + sign * middleSeparation)
        val point = Offset(x, y + sign * (halfTravel + (middleSeparation - halfTravel) * eased))
        drawLine(GuideAccent.copy(alpha = .25f + .25f * glowStrength(time)), origin, target, 2.dp.toPx())
        pulseCircle(origin, radius, time)
        pointerCue(point, time, held = signal > .35f)
    }
}
