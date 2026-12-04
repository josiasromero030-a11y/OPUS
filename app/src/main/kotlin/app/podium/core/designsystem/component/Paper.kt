package app.podium.core.designsystem.component

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOut
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.podium.core.designsystem.artwork.ArtworkImage
import app.podium.core.designsystem.theme.PodiumMotion
import app.podium.core.designsystem.theme.PodiumTheme
import app.podium.core.designsystem.tonal.CarbonRadius
import app.podium.core.designsystem.tonal.ContinuousShape
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.delay

/**
 * The "infinite paper" (D-29, D-30): every screen is a column on one sheet. A list curves along an
 * arc that mirrors the Wheel's right side, using the original position-based circular geometry.
 * The guide itself stays invisible. The main menu previews the focused item at middle-right.
 * [PaperGeometry] holds the measurements.
 */
object Paper {
    /** How much smaller a glimpse sits than its column: a step away. */
    const val DistantScale = 0.94f

    /** Gap between the rows' right edge and the arc. */
    val ArcGap: Dp = 12.dp
}

/** How the main menu's preview fades during navigation. */
val LocalPaperDecor = staticCompositionLocalOf<@Composable () -> Modifier> { { Modifier } }

/**
 * The navigation's own enter and exit for the column being composed (null outside a move, in
 * miniatures and previews). A screen uses it to choreograph its anchor inside the move — Now
 * Playing's cover settling into place (D-65) — never to delay what the listener can operate.
 */
val LocalColumnTransition = staticCompositionLocalOf<AnimatedVisibilityScope?> { null }

/** Horizontal padding rows use; paper lists narrow it because the peek strip already gives air. */
val LocalRowPadding = staticCompositionLocalOf { 20.dp }

/** What the next column looks like, previewed beyond the arc while an item is focused (D-29). */
sealed interface MenuPreview {
    data object None : MenuPreview

    /** Artwork that slowly cycles with a crossfade; [round] for artists. */
    data class Artwork(val uris: List<String>, val round: Boolean = false) : MenuPreview

    /** Covers that step sideways, one at a time, like a record rack being browsed. */
    data class Carousel(val uris: List<String>) : MenuPreview

    /** A colour (a finish, a theme's display). */
    data class Swatch(val color: Color) : MenuPreview

    /** The device's own geometry (settings). */
    data object Instrument : MenuPreview
}

/**
 * The next column, seen from a little way off: smaller, dimmer and slightly soft, and never a card
 * (no frame, no shadow). Cycles change only every few seconds and the display rests between.
 */
@Composable
fun PreviewPane(preview: MenuPreview, size: Dp, modifier: Modifier = Modifier) {
    val colors = PodiumTheme.colors
    val motion = PodiumTheme.motion
    val distance = modifier.distant()
    val corner = previewCorner()
    when (preview) {
        MenuPreview.None -> Unit
        is MenuPreview.Swatch -> Box(distance.size(size).clip(previewShape(corner)).background(preview.color))
        is MenuPreview.Artwork, is MenuPreview.Carousel -> {
            val uris = if (preview is MenuPreview.Artwork) preview.uris else (preview as MenuPreview.Carousel).uris
            if (uris.isEmpty()) return
            val round = preview is MenuPreview.Artwork && preview.round
            val sideways = preview is MenuPreview.Carousel
            var index by remember(uris) { mutableIntStateOf(0) }
            LaunchedEffect(uris, motion.reduced) {
                if (motion.reduced || uris.size < 2) return@LaunchedEffect
                while (true) {
                    delay(if (sideways) 3_200 else 4_200)
                    index = (index + 1) % uris.size
                }
            }
            AnimatedContent(
                targetState = index,
                transitionSpec = {
                    if (sideways) {
                        slideInHorizontally(tween(700, easing = FastOutSlowInEasing)) { it } togetherWith
                            slideOutHorizontally(tween(700, easing = FastOutSlowInEasing)) { -it }
                    } else {
                        (fadeIn(tween(1_100)) + slideInHorizontally(tween(1_100)) { it / 14 }) togetherWith fadeOut(tween(900))
                    }
                },
                modifier = distance,
                label = "previewCycle",
            ) { i ->
                Box(Modifier.size(size).clip(if (round) CircleShape else previewShape(corner))) {
                    ArtworkImage(uris[i % uris.size], size, fallbackText = "", modifier = Modifier.fillMaxSize())
                }
            }
        }
        MenuPreview.Instrument -> {
            // The Wheel, drawn as an instrument diagram; a single point steps around it now and then.
            val angle = remember { Animatable(0f) }
            LaunchedEffect(motion.reduced) {
                if (motion.reduced) return@LaunchedEffect
                while (true) {
                    delay(3_600)
                    angle.animateTo(angle.value + 72f, tween(1_200, easing = FastOutSlowInEasing))
                }
            }
            Canvas(distance.size(size)) {
                val c = center
                val r = this.size.minDimension / 2f * 0.92f
                val stroke = Stroke(width = 1.5.dp.toPx())
                drawCircle(colors.labelSecondary, radius = r, center = c, style = stroke)
                drawCircle(colors.labelSecondary, radius = r * 0.38f, center = c, style = stroke)
                val a = Math.toRadians(angle.value.toDouble() - 90)
                val ringR = (r + r * 0.38f) / 2f
                drawCircle(colors.labelPrimary, radius = 4.dp.toPx(), center = Offset(c.x + ringR * cos(a).toFloat(), c.y + ringR * sin(a).toFloat()))
            }
        }
    }
}

/**
 * The paper's geometry for a screen of [width] × [height] whose readable region is inset by
 * [padTop] and [padBottom] (D-29, after the user's sketch): a ")" arc whose apex sits at mid-height
 * near the right, with rows that ride it during movement. The main menu reserves room for a
 * preview beyond the arc. The same geometry supplies the navigation animation's side anchors.
 */
class PaperGeometry(
    val width: Dp,
    val height: Dp,
    val padTop: Dp,
    val padBottom: Dp,
    reservePreview: Boolean = true,
) {
    val readable: Dp = (height - padTop - padBottom).coerceAtLeast(1.dp)
    val centreY: Dp = padTop + readable / 2
    private val previewApex: Dp = width * 0.80f
    val apexX: Dp = if (reservePreview) previewApex else width - 12.dp
    private val radius: Dp = readable * 1.25f
    private val previewColumnWidth: Dp = width * 0.60f
    val columnLeft: Dp = previewApex - Paper.ArcGap - previewColumnWidth
    val columnWidth: Dp = previewColumnWidth + (apexX - previewApex)
    val boxHeight: Dp = minOf(readable * 0.34f, width - previewApex - 24.dp).coerceAtLeast(1.dp)
    val boxTop: Dp = centreY - boxHeight / 2
    /** Scale at which a whole screen fits a box's height. */
    val miniScale: Float = boxHeight / height
    val rightBoxX: Dp = previewApex + 12.dp

    /**
     * The right box's tile as it is drawn — a step away ([Paper.DistantScale], about the box's
     * middle) — and a whole column at the scale that fills exactly that frame (D-66). A column
     * growing out of the box or sinking into it starts or ends in this frame, its left edge on the
     * tile's and centred on the box's middle, so the tile hands over to the column (and back)
     * without a jump in size or place: the box shows the column's artwork, not the column, so the
     * frame is what can match.
     */
    val tileScale: Float = miniScale * Paper.DistantScale
    val tileLeft: Dp = rightBoxX + boxHeight * (1f - Paper.DistantScale) / 2

    /** The previous column's box mirrors the next one: the same square, running off the left edge. */
    val leftBoxRight: Dp = columnLeft - 10.dp
    val leftBoxX: Dp = leftBoxRight - boxHeight

    /** The previous column is shown zoomed in on the middle of its list, where the item that led here sits. */
    val peekScale: Float = (boxHeight / readable * 1.6f).coerceAtMost(0.6f)

    /** Where the previous screen's top-left sits, at [peekScale]: its labels start at the box's visible edge, its middle at the box's. */
    val peekOriginX: Dp = maxOf(leftBoxX, 0.dp) + 4.dp - columnLeft * peekScale
    val peekOriginY: Dp = centreY - centreY * peekScale

    /**
     * The previous screen as the glimpse finally shows it (D-63): [peekScale], then a step away
     * ([Paper.DistantScale], about the box's middle). A column moving into the left box ends at
     * this size and place as it fades from view.
     */
    val glimpseScale: Float = peekScale * Paper.DistantScale
    val glimpseOriginX: Dp = (leftBoxX + boxHeight / 2) + (peekOriginX - (leftBoxX + boxHeight / 2)) * Paper.DistantScale
    val glimpseOriginY: Dp = centreY + (peekOriginY - centreY) * Paper.DistantScale

    /** How far left of the apex the arc (and a row) sits at [dy] from mid-height. */
    fun bend(dy: Dp): Dp {
        val r = radius.value
        val d = dy.value.coerceIn(-r, r)
        return (r - sqrt(r * r - d * d)).dp
    }

    fun arcX(y: Dp): Dp = apexX - bend(y - centreY)

    /** 0 at mid-height, 1 at either end of the readable region: drives the ends' fade and blur. */
    fun depth(y: Dp): Float = (kotlin.math.abs((y - centreY).value) / (readable.value / 2f)).coerceIn(0f, 1f)

    /** 1 inside the readable region, falling to 0 within [fade] beyond it — rows never drift under the title or the mini player. */
    fun within(y: Dp, fade: Dp = 24.dp): Float {
        val out = maxOf(padTop - y, y - (height - padBottom), 0.dp)
        return (1f - out / fade).coerceIn(0f, 1f)
    }
}

/**
 * Where each column's lit row sits (its centre, in the column's own pixels), by the column's key
 * (D-61). The navigation animation uses it to align the lit row with the left anchor.
 */
class PaperLenses {
    private val centres = HashMap<Any, Float>()

    fun record(key: Any, centrePx: Float) {
        centres[key] = centrePx
    }

    fun centreOf(key: Any?): Float? = key?.let(centres::get)
}

val LocalPaperLenses = staticCompositionLocalOf<PaperLenses?> { null }

/** The key the column being composed is known by in [PaperLenses]. */
val LocalPaperKey = staticCompositionLocalOf<Any?> { null }

/** True while composing a live miniature of another column: no input, no glimpses, no side effects. */
val LocalMiniature = staticCompositionLocalOf { false }

/** In a miniature, the item (by list key) that led to the current column, shown focused. */
val LocalMiniatureFocusKey = staticCompositionLocalOf<String?> { null }

/** The main menu preview is dimmer, a touch smaller, and softly out of focus. */
@Composable
private fun Modifier.distant(): Modifier {
    val dark = PodiumTheme.colors.isDark
    return graphicsLayer {
        alpha = if (dark) 0.6f else 0.68f
        scaleX = Paper.DistantScale
        scaleY = Paper.DistantScale
    }.blur(1.5.dp)
}

@Composable
private fun previewShape(corner: Dp): Shape =
    if (PodiumTheme.colors.isIndustrial) RoundedCornerShape(corner) else ContinuousShape(corner)

@Composable
internal fun previewCorner(): Dp = when {
    PodiumTheme.colors.isIndustrial -> 2.dp
    PodiumTheme.colors.isTonal -> CarbonRadius.band
    else -> 6.dp
}

private const val PaperTransitionMillis = PodiumMotion.SpatialMillis

/** The new column follows an arc from the right as the current column recedes left. */
fun paperForward(
    g: PaperGeometry,
    density: Density,
    reduced: Boolean,
    leaving: Float?,
): ContentTransform {
    if (reduced) return fadeIn(tween(160)) togetherWith fadeOut(tween(120))
    val (right, left, lift) = paperPoints(g, density)
    return paperMove(
        enterFrom = right,
        enterScale = g.tileScale,
        exitTo = left + litToLeftBox(g, density, leaving),
        exitScale = g.glimpseScale,
        lift = lift,
    )
}

/** Back along the paper: the previous column rises out of its box into focus; the current one sinks into the next box. */
fun paperBack(
    g: PaperGeometry,
    density: Density,
    reduced: Boolean,
    coming: Float?,
): ContentTransform {
    if (reduced) return fadeIn(tween(160)) togetherWith fadeOut(tween(120))
    val (right, left, lift) = paperPoints(g, density)
    return paperMove(
        enterFrom = left + litToLeftBox(g, density, coming),
        enterScale = g.glimpseScale,
        exitTo = right,
        exitScale = g.tileScale,
        lift = lift,
    )
}

/** Align the lit row with the vertical midpoint at the left animation anchor. */
private fun litToLeftBox(g: PaperGeometry, density: Density, litY: Float?): IntOffset = with(density) {
    val lit = litY ?: return IntOffset.Zero
    IntOffset(0, ((g.centreY.toPx() - lit) * g.glimpseScale).roundToInt())
}

private fun paperMove(enterFrom: IntOffset, enterScale: Float, exitTo: IntOffset, exitScale: Float, lift: Int): ContentTransform {
    val d = PaperTransitionMillis
    val spatial = PodiumMotion.Spatial
    // The column coming in rises out of its box along an arc; the one leaving dips into the other.
    // Fade the leaving column before it settles at the edge, where its shrunken rows would look like a smear.
    val enter = slideIn(arc(enterFrom, IntOffset.Zero, IntOffset(enterFrom.x / 2, enterFrom.y - lift), d)) { enterFrom } +
        scaleIn(tween(d, easing = spatial), initialScale = enterScale) +
        fadeIn(tween(d * 65 / 100, easing = spatial))
    val exit = slideOut(arc(IntOffset.Zero, exitTo, IntOffset(exitTo.x / 2, exitTo.y + lift), d)) { exitTo } +
        scaleOut(tween(d, easing = spatial), targetScale = exitScale) +
        fadeOut(tween(d * 35 / 100, delayMillis = d * 20 / 100, easing = PodiumMotion.Standard))
    return enter togetherWith exit
}

/**
 * A move from [from] to [to] along the arc through [through] (its midpoint), timed by one curve
 * end to end ([PodiumMotion.Spatial]): the path is a quadratic curve, sampled finely at eased
 * times, so the speed never dips part-way and the first frame already moves.
 */
private fun arc(from: IntOffset, to: IntOffset, through: IntOffset, durationMillis: Int) = keyframes<IntOffset> {
    this.durationMillis = durationMillis
    // The control point that makes the curve pass through [through] halfway.
    val cx = 2f * through.x - (from.x + to.x) / 2f
    val cy = 2f * through.y - (from.y + to.y) / 2f
    for (i in 0..ArcSamples) {
        val time = i / ArcSamples.toFloat()
        val t = PodiumMotion.Spatial.transform(time)
        val u = 1f - t
        val x = u * u * from.x + 2f * u * t * cx + t * t * to.x
        val y = u * u * from.y + 2f * u * t * cy + t * t * to.y
        IntOffset(x.roundToInt(), y.roundToInt()) at (durationMillis * i / ArcSamples) using LinearEasing
    }
}

private const val ArcSamples = 30

/** Centre offsets at the right and left animation anchors, and how far the path arcs. */
private fun paperPoints(g: PaperGeometry, density: Density): Triple<IntOffset, IntOffset, Int> = with(density) {
    val right = IntOffset(
        (g.tileLeft + g.width * g.tileScale / 2 - g.width / 2).roundToPx(),
        (g.centreY - g.height / 2).roundToPx(),
    )
    val left = IntOffset(
        (g.glimpseOriginX + g.width * g.glimpseScale / 2 - g.width / 2).roundToPx(),
        (g.glimpseOriginY + g.height * g.glimpseScale / 2 - g.height / 2).roundToPx(),
    )
    Triple(right, left, (g.height * 0.12f).roundToPx())
}
