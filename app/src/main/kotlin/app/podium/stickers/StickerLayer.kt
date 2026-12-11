package app.podium.stickers

import app.podium.core.designsystem.i18n.LocalAppLanguage

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.podium.core.designsystem.shell.ShellSurface
import androidx.compose.ui.platform.LocalDensity
import app.podium.core.designsystem.theme.PodiumTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Which stuck sticker is being arranged (its placement id), shared by the editor and its bar. */
@Stable
class StickerEditorState(private val store: StickerStore? = null) {
    var selected: String? by mutableStateOf(store?.selectedPlacement)
        private set

    fun select(id: String?) {
        selected = id
        store?.select(id)
    }

    // Draw the placement under the fingers immediately. Save it once, on release.
    var live: StickerPlacement? by mutableStateOf(null)

    fun current(placement: StickerPlacement): StickerPlacement = live?.takeIf { it.id == placement.id } ?: placement
}

/**
 * The listener's stickers, stuck on the Podium (D-55): drawn in the object's own coordinates so
 * they move, turn and recede with it. Only drawn — never touched — so the Wheel and the screen
 * beneath work as ever. The layer only needs the case geometry, never the display content.
 */
@Composable
fun StickerLayer(
    store: StickerStore,
    modifier: Modifier = Modifier,
    editor: StickerEditorState? = null,
    surface: ShellSurface? = null,
    freezeGeometry: Boolean = false,
) {
    val placements by store.placements.collectAsStateWithLifecycle()
    if (editor != null) {
        LaunchedEffect(placements) {
            val selected = editor.selected
            if (selected != null && placements.none { it.id == selected }) editor.select(null)
        }
    }
    if (placements.isEmpty()) return
    val images = rememberStickerImages(store, placements.mapTo(HashSet()) { it.stickerId })
    val ordered = remember(placements) { placements.sortedBy { it.z } }
    val layout = remember { StickerLayout() }
    Canvas(modifier.fillMaxSize().graphicsLayer { clip = true }) {
        val geometry = surface?.geometry(freezeGeometry)
        if (surface != null && geometry == null) return@Canvas
        val fit = layout.rules(geometry, 3.dp.toPx(), 13.dp.toPx())
        val plane = geometry?.size ?: size
        val keyboard = surface?.keyboardBounds
        fun DrawScope.drawPlacements() {
            for (p in ordered) {
                val image = images[p.stickerId] ?: continue
                val placement = editor?.live?.takeIf { it.id == p.id }
                    ?: if (fit == null) p else fit.fit(p, image.height.toFloat() / image.width)
                if (placement != null) drawSticker(image, placement, plane)
            }
        }
        if (keyboard == null) drawPlacements()
        else clipRect(keyboard.left, keyboard.top, keyboard.right, keyboard.bottom, ClipOp.Difference) {
            drawPlacements()
        }
    }
}

private class StickerLayout {
    private var geometry: ShellSurface.Geometry? = null
    private var clearance = 0f
    private var corner = 0f
    private var fit: StickerFit? = null

    fun rules(current: ShellSurface.Geometry?, clearance: Float, corner: Float): StickerFit? {
        if (geometry != current || this.clearance != clearance || this.corner != corner) {
            geometry = current
            this.clearance = clearance
            this.corner = corner
            fit = current?.let { StickerFit(it.size, it.obstacles, clearance, corner) }
        }
        return fit
    }
}

/**
 * Arranging (STICKER_EDITING): a touch on a sticker chooses it and brings it to the top; one finger
 * moves it, two fingers resize and turn it (anywhere, so small stickers stay easy). A touch away
 * from every sticker lets go of the chosen one. Covers the object, so nothing beneath is operated.
 */
@Composable
fun StickerEditor(
    store: StickerStore,
    editor: StickerEditorState,
    modifier: Modifier = Modifier,
    surface: ShellSurface? = null,
    freezeGeometry: Boolean = false,
    accessibilityDescription: String? = null,
    onGestureApplied: (() -> Unit)? = null,
) {
    val copyLanguage = LocalAppLanguage.current
    val placements by store.placements.collectAsStateWithLifecycle()
    val images = rememberStickerImages(store, placements.mapTo(HashSet()) { it.stickerId })
    val latestImages by rememberUpdatedState(images)
    val gestureApplied by rememberUpdatedState(onGestureApplied)
    val minTouch = with(LocalDensity.current) { 48.dp.toPx() }
    val reduced = PodiumTheme.motion.reduced
    val scope = rememberCoroutineScope()
    val layout = remember { StickerLayout() }
    Canvas(
        modifier
            .fillMaxSize()
            .semantics { contentDescription = accessibilityDescription ?: copyLanguage.text("Your Podium's stickers. Drag one to move it; two fingers resize and turn it.") }
            .pointerInput(store, editor, surface, minTouch, reduced, freezeGeometry) {
                var settle: Job? = null
                awaitEachGesture {
                    val down = awaitFirstDown()
                    if (freezeGeometry) return@awaitEachGesture
                    settle?.cancel()
                    editor.live = null
                    val geometry = surface?.geometry(freezeGeometry)
                    if (surface != null && geometry == null) return@awaitEachGesture
                    val box = geometry?.size ?: Size(size.width.toFloat(), size.height.toFloat())
                    val fit = layout.rules(geometry, 3.dp.toPx(), 13.dp.toPx())
                    val placed = store.placements.value.mapNotNull { saved ->
                        val current = editor.current(saved)
                        val image = latestImages[current.stickerId] ?: return@mapNotNull null
                        if (fit == null) current else fit.fit(current, image.height.toFloat() / image.width)
                    }
                    val hit = hitTest(placed, latestImages, down.position, box, minTouch)
                    if (hit != null) {
                        editor.select(hit.id)
                        store.raise(hit.id)
                    }
                    val targetId = hit?.id ?: editor.selected
                    var travelled = 0f
                    val initial = targetId?.let { id -> placed.firstOrNull { it.id == id } }
                    var moving = initial
                    var finished = false
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.count { it.pressed }
                            if (pressed == 0) break
                            travelled += event.changes.sumOf { abs(it.positionChange().x.toDouble()) + abs(it.positionChange().y.toDouble()) }.toFloat()
                            // One finger moves only the sticker it touched; two fingers work on the chosen one.
                            val current = moving
                            if (current != null && (hit != null || pressed >= 2)) {
                                val pan = event.calculatePan()
                                val zoom = event.calculateZoom()
                                val turn = event.calculateRotation()
                                val next = fit?.gesture(current, pan, zoom, turn)
                                    ?: StickerStore.clamp(current.copy(
                                        x = current.x + pan.x / box.width,
                                        y = current.y + pan.y / box.height,
                                        scale = current.scale * zoom,
                                        rotation = current.rotation + turn,
                                    ))
                                if (next != current) {
                                    moving = next
                                    editor.live = next
                                }
                            }
                            event.changes.forEach { it.consume() }
                        }
                        finished = true
                    } finally {
                        val moved = editor.live
                        if (moved != null && moved.id == targetId) {
                            val saved = store.placements.value.firstOrNull { it.id == moved.id }
                            val image = latestImages[moved.stickerId]
                            if (finished && saved != null && image != null && initial != null) {
                                val requested = moved.copy(z = saved.z)
                                val valid = if (fit == null) requested else fit.drop(requested, image.height.toFloat() / image.width)
                                if (valid != null) {
                                    store.update(valid)
                                    if (kotlin.math.abs(valid.x - initial.x) > .012f ||
                                        kotlin.math.abs(valid.y - initial.y) > .012f ||
                                        kotlin.math.abs(valid.scale - initial.scale) > .015f ||
                                        kotlin.math.abs(valid.rotation - initial.rotation) > 3f
                                    ) gestureApplied?.invoke()
                                }
                                val destination = valid ?: initial
                                if (!reduced && destination != requested && fit != null) {
                                    settle = scope.launch {
                                        animate(0f, 1f, animationSpec = tween(180)) { fraction, _ ->
                                            editor.live = requested.interpolate(destination, fraction)
                                        }
                                        editor.live = null
                                    }
                                } else editor.live = null
                            } else editor.live = null
                        } else if (finished && hit == null && travelled < viewConfiguration.touchSlop) {
                            editor.select(null)
                        }
                    }
                }
            },
    ) {
        val geometry = surface?.geometry(freezeGeometry)
        if (surface != null && geometry == null) return@Canvas
        val selected = placements.firstOrNull { it.id == editor.selected } ?: return@Canvas
        val image = images[selected.stickerId] ?: return@Canvas
        val fit = layout.rules(geometry, 3.dp.toPx(), 13.dp.toPx())
        val placement = editor.live?.takeIf { it.id == selected.id }
            ?: if (fit == null) selected else fit.fit(selected, image.height.toFloat() / image.width)
        if (placement != null) drawSelection(image, placement, geometry?.size ?: size)
    }
}

private fun StickerPlacement.interpolate(to: StickerPlacement, fraction: Float): StickerPlacement {
    val turn = ((to.rotation - rotation) % 360f + 540f) % 360f - 180f
    return copy(
        x = x + (to.x - x) * fraction,
        y = y + (to.y - y) * fraction,
        scale = scale + (to.scale - scale) * fraction,
        rotation = rotation + turn * fraction,
    )
}

/** The sticker images for [ids], decoded off the main thread; the last set stays while the next loads. */
@Composable
internal fun rememberStickerImages(store: StickerStore, ids: Set<String>, maxSide: Int = StickerArt.MAX_SIDE): Map<String, ImageBitmap> {
    var images by remember(store) { mutableStateOf<Map<String, ImageBitmap>>(emptyMap()) }
    LaunchedEffect(store, ids, maxSide) {
        val known = images
        images = withContext(Dispatchers.IO) {
            ids.mapNotNull { id -> (known[id] ?: store.image(id, maxSide)?.asImageBitmap())?.let { id to it } }.toMap()
        }
    }
    return images
}

/** One sticker at its placement: centred at (x, y), [StickerPlacement.scale] of the object's width wide, turned. */
internal fun DrawScope.drawSticker(image: ImageBitmap, p: StickerPlacement, plane: Size = size) {
    val w = p.scale * plane.width
    val h = w * image.height / image.width
    val cx = p.x * plane.width
    val cy = p.y * plane.height
    val target = IntOffset((cx - w / 2).roundToInt(), (cy - h / 2).roundToInt())
    val targetSize = IntSize(w.roundToInt().coerceAtLeast(1), h.roundToInt().coerceAtLeast(1))
    val shadow = IntOffset(0, 0.55.dp.roundToPx().coerceAtLeast(1))
    withTransform({ rotate(p.rotation, Offset(cx, cy)) }) {
        drawImage(image, srcSize = IntSize(image.width, image.height), dstOffset = target + shadow,
            dstSize = targetSize, alpha = .14f, colorFilter = StickerContact, filterQuality = FilterQuality.Medium)
        drawImage(
            image,
            srcOffset = IntOffset.Zero,
            srcSize = IntSize(image.width, image.height),
            dstOffset = target,
            dstSize = targetSize,
            filterQuality = FilterQuality.Medium,
        )
    }
}

private val StickerContact = ColorFilter.tint(Color.Black)

/** The chosen sticker's outline: a fine dashed line, lit on dark, around its turned bounds. */
private fun DrawScope.drawSelection(image: ImageBitmap, p: StickerPlacement, plane: Size) {
    val w = p.scale * plane.width
    val h = w * image.height / image.width
    val cx = p.x * plane.width
    val cy = p.y * plane.height
    val pad = 6.dp.toPx()
    withTransform({ rotate(p.rotation, Offset(cx, cy)) }) {
        val topLeft = Offset(cx - w / 2 - pad, cy - h / 2 - pad)
        val box = Size(w + pad * 2, h + pad * 2)
        drawRect(Color.Black.copy(alpha = 0.45f), topLeft, box, style = Stroke(width = 3.dp.toPx()))
        drawRect(
            Color.White,
            topLeft,
            box,
            style = Stroke(width = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 5.dp.toPx()))),
        )
    }
}

/**
 * The top-most placement under [point] (object pixels), or null. A sticker's bounds are its turned
 * rectangle, at least [minTouch] across so even a tiny sticker can be taken hold of.
 */
internal fun hitTest(
    placements: List<StickerPlacement>,
    images: Map<String, ImageBitmap>,
    point: Offset,
    box: Size,
    minTouch: Float,
): StickerPlacement? {
    for (p in placements.sortedByDescending { it.z }) {
        val image = images[p.stickerId] ?: continue
        val w = p.scale * box.width
        val h = w * image.height / image.width
        if (contains(p, w, h, point, box, minTouch)) return p
    }
    return null
}

/** Whether [point] falls in the placement's turned [w]×[h] rectangle (at least [minTouch] across). */
internal fun contains(p: StickerPlacement, w: Float, h: Float, point: Offset, box: Size, minTouch: Float): Boolean {
    val dx = point.x - p.x * box.width
    val dy = point.y - p.y * box.height
    val a = Math.toRadians(-p.rotation.toDouble())
    val lx = dx * cos(a) - dy * sin(a)
    val ly = dx * sin(a) + dy * cos(a)
    return abs(lx) <= maxOf(w, minTouch) / 2 && abs(ly) <= maxOf(h, minTouch) / 2
}
