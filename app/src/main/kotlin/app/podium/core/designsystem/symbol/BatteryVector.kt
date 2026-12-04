package app.podium.core.designsystem.symbol

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** Dynamic battery construction with shared device-state semantics. */
internal fun batteryVector(percent: Int, charging: Boolean, ink: Color, paper: Color): ImageVector {
    val b = ImageVector.Builder("PodiumBattery", 26.dp, 12.dp, 26f, 12f)
    fun PathBuilder.round(l: Float, t: Float, r: Float, bottom: Float, radius: Float) {
        moveTo(l+radius,t); lineTo(r-radius,t); quadTo(r,t,r,t+radius); lineTo(r,bottom-radius)
        quadTo(r,bottom,r-radius,bottom); lineTo(l+radius,bottom); quadTo(l,bottom,l,bottom-radius)
        lineTo(l,t+radius); quadTo(l,t,l+radius,t); close()
    }
    b.path(fill=null, stroke=SolidColor(ink), strokeLineWidth=1.1f, strokeLineCap=StrokeCap.Round, strokeLineJoin=StrokeJoin.Round) {
        round(.6f,.7f,22.7f,11.3f,2.7f)
    }
    b.path(fill=SolidColor(ink.copy(alpha=ink.alpha*.55f))) { round(24f,4f,25.5f,8f,.65f) }
    val amount = percent.coerceIn(0,100) / 100f
    if (amount > 0) b.path(fill=SolidColor(ink)) { round(2.2f,2.3f,2.2f+18.8f*amount,9.7f,minOf(1.2f,9.4f*amount)) }
    if (charging) b.path(fill=SolidColor(if (percent >= 55) paper else ink)) {
        moveTo(12.5f,1.9f); lineTo(8.8f,6.5f); lineTo(11.6f,6.5f)
        lineTo(10.5f,10.1f); lineTo(14.6f,5.1f); lineTo(11.8f,5.1f); close()
    }
    return b.build()
}
