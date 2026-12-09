package app.podium.core.designsystem.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned

/** Occupied areas in the untransformed plane of the case. Used by decorations on the case. */
@Stable
class ShellSurface {
    enum class Part { DISPLAY, WHEEL, ACCESSORIES, SIGNATURE, WORDMARK, INDICATORS, OUTPUT, VOLUME, KEYBOARD }

    data class Geometry(val size: Size, val obstacles: List<Rect>)

    private var coordinates: LayoutCoordinates? = null
    private val parts = mutableStateMapOf<Part, Rect>()

    private var size by mutableStateOf(Size.Zero)
    private var lastGeometry: Geometry? = null

    val keyboardBounds: Rect? get() = parts[Part.KEYBOARD]
    internal fun partBounds(part: Part): Rect? = parts[part]

    /** One reference plane for placement and drawing, even while the keyboard resizes the window. */
    fun geometry(frozen: Boolean): Geometry? {
        if (frozen && lastGeometry != null) return lastGeometry
        if (Part.DISPLAY in parts && Part.WHEEL in parts && size.width > 0f && size.height > 0f) {
            val obstacles = parts.filterKeys { it != Part.KEYBOARD }.values.toList()
            if (lastGeometry?.size != size || lastGeometry?.obstacles != obstacles) {
                lastGeometry = Geometry(size, obstacles)
            }
        }
        return lastGeometry
    }

    fun face(modifier: Modifier = Modifier): Modifier = modifier.onGloballyPositioned { face ->
        coordinates = face
        size = Size(face.size.width.toFloat(), face.size.height.toFloat())
    }

    @Composable
    fun bounds(part: Part): Modifier {
        DisposableEffect(this, part) { onDispose { parts.remove(part) } }
        return Modifier.onGloballyPositioned { child ->
            val face = coordinates?.takeIf { it.isAttached } ?: return@onGloballyPositioned
            val topLeft = face.localPositionOf(child, Offset.Zero)
            val bottomRight = face.localPositionOf(child, Offset(child.size.width.toFloat(), child.size.height.toFloat()))
            parts[part] = Rect(topLeft, bottomRight)
        }
    }
}
