package app.podium.core.designsystem.shell

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** Twenty physical-looking LCD segments and a three-digit level, all drawn as crisp vectors. */
internal fun DrawScope.drawLcdVolume(value: Float, ink: Color, illumination: Float) {
    val right = size.width - 28.dp.toPx()
    val step = right.coerceAtLeast(1f) / 20
    val h = 8.dp.toPx()
    val y = center.y - h / 2
    val filled = (value * 20).roundToInt()
    repeat(20) { i ->
        val x = i * step
        val active = i < filled
        if (active && illumination > 0f) drawRoundRect(ink.copy(alpha = illumination * 0.12f),
            Offset(x - 1.dp.toPx(), y - 1.dp.toPx()), Size(step + 1.dp.toPx(), h + 2.dp.toPx()), CornerRadius(1.dp.toPx()))
        drawRoundRect(ink.copy(alpha = if (active) 1f else 0.13f), Offset(x, y), Size((step - 1.3.dp.toPx()).coerceAtLeast(0.5f), h), CornerRadius(0.6.dp.toPx()))
    }
    val digits = (value * 100).roundToInt().toString().padStart(3, '0')
    val masks = intArrayOf(0x3F, 0x06, 0x5B, 0x4F, 0x66, 0x6D, 0x7D, 0x07, 0x7F, 0x6F)
    digits.forEachIndexed { i, digit ->
        val x = size.width - 22.dp.toPx() + i * 7.dp.toPx()
        val w = 4.dp.toPx()
        val mid = y + h / 2
        val segments = listOf(
            Offset(x,y) to Offset(x+w,y), Offset(x+w,y) to Offset(x+w,mid),
            Offset(x+w,mid) to Offset(x+w,y+h), Offset(x,y+h) to Offset(x+w,y+h),
            Offset(x,mid) to Offset(x,y+h), Offset(x,y) to Offset(x,mid), Offset(x,mid) to Offset(x+w,mid))
        segments.forEachIndexed { bit, (a,b) ->
            drawLine(ink.copy(alpha = if (masks[digit.digitToInt()] and (1 shl bit) != 0) 1f else 0.10f), a,b, 0.8.dp.toPx(), StrokeCap.Round)
        }
    }
}
