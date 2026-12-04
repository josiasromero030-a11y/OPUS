package app.podium.stickers

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Conservative bounds for the complete rotated image, including transparent margins. */
internal class StickerFit(
    private val size: Size,
    obstacles: Collection<Rect>,
    private val clearance: Float,
    corner: Float,
) {
    private fun halfSize(scale: Float, rotation: Float, aspect: Float): Offset {
        val angle = Math.toRadians(rotation.toDouble())
        val c = abs(cos(angle)).toFloat()
        val s = abs(sin(angle)).toFloat()
        val halfWidth = scale * size.width / 2f
        val halfHeight = halfWidth * aspect
        return Offset(c * halfWidth + s * halfHeight, s * halfWidth + c * halfHeight)
    }

    private fun limits(half: Offset) = Rect(
        clearance + half.x, clearance + half.y,
        size.width - clearance - half.x, size.height - clearance - half.y,
    )

    private val blocked = (obstacles + listOf(
        Rect(0f, 0f, corner, corner), Rect(size.width - corner, 0f, size.width, corner),
        Rect(0f, size.height - corner, corner, size.height),
        Rect(size.width - corner, size.height - corner, size.width, size.height),
    )).filter { it.width > 0 && it.height > 0 }.map { it.inflate(clearance) }

    private fun fitsAt(point: Offset, half: Offset, limits: Rect): Boolean {
        // Allow a fraction of a pixel for the round-trip through stored normalized coordinates.
        val tolerance = .01f
        return point.x >= limits.left - tolerance && point.x <= limits.right + tolerance &&
            point.y >= limits.top - tolerance && point.y <= limits.bottom + tolerance &&
            blocked.none {
                point.x + half.x > it.left + tolerance && point.x - half.x < it.right - tolerance &&
                    point.y + half.y > it.top + tolerance && point.y - half.y < it.bottom - tolerance
            }
    }

    private fun center(p: StickerPlacement) = Offset(p.x * size.width, p.y * size.height)
    private fun StickerPlacement.at(point: Offset) = copy(x = point.x / size.width, y = point.y / size.height)

    private fun nearest(point: Offset, half: Offset): Offset? {
        val limits = limits(half)
        if (limits.left > limits.right || limits.top > limits.bottom) return null
        val bounded = Offset(point.x.coerceIn(limits.left, limits.right), point.y.coerceIn(limits.top, limits.bottom))
        if (fitsAt(bounded, half, limits)) return bounded
        // The nearest free point must share the requested coordinate or lie on an obstacle edge.
        val xs = listOf(bounded.x, limits.left, limits.right) + blocked.flatMap { listOf(it.left - half.x, it.right + half.x) }
        val ys = listOf(bounded.y, limits.top, limits.bottom) + blocked.flatMap { listOf(it.top - half.y, it.bottom + half.y) }
        var best: Offset? = null
        var distance = Float.POSITIVE_INFINITY
        for (x in xs) for (y in ys) {
            val candidate = Offset(x, y)
            val squared = (candidate - point).getDistanceSquared()
            if (squared < distance && fitsAt(candidate, half, limits)) {
                best = candidate
                distance = squared
            }
        }
        return best
    }

    /** Project a saved placement for this layout without rewriting its preferred coordinates. */
    fun fit(placement: StickerPlacement, aspect: Float): StickerPlacement? {
        if (size.width <= 0f || size.height <= 0f) return null
        val p = StickerStore.clamp(placement)
        val point = center(p)
        fun atScale(scale: Float) = nearest(point, halfSize(scale, p.rotation, aspect))
        atScale(p.scale)?.let { return p.at(it) }
        var low = StickerStore.MIN_SCALE
        var high = p.scale
        var found = atScale(low) ?: return null
        repeat(9) {
            val mid = (low + high) / 2f
            val candidate = atScale(mid)
            if (candidate == null) {
                high = mid
            } else {
                low = mid
                found = candidate
            }
        }
        return p.copy(scale = low).at(found)
    }

    /** During a gesture the fingers can take the sticker across any part of the case. */
    fun gesture(current: StickerPlacement, pan: Offset, zoom: Float, turn: Float): StickerPlacement =
        current.at(center(current) + pan).let {
            it.copy(
                scale = (current.scale * zoom).coerceIn(StickerStore.MIN_SCALE, StickerStore.MAX_SCALE),
                rotation = current.rotation + turn,
            )
        }

    /** Snap the transformed footprint to the closest legal position, keeping size and angle. */
    fun drop(placement: StickerPlacement, aspect: Float): StickerPlacement? {
        val normalized = StickerStore.clamp(placement)
        val half = halfSize(normalized.scale, normalized.rotation, aspect)
        return nearest(center(placement), half)?.let { normalized.at(it) }
    }
}
