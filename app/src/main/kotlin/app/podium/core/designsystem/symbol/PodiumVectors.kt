package app.podium.core.designsystem.symbol

import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** Shared Podium vector geometry for functional controls. */
private val vectors = mutableMapOf<Triple<PodiumSymbol, Boolean, Int>, ImageVector>()

internal fun podiumVector(symbol: PodiumSymbol, filled: Boolean, weight: Int): ImageVector = synchronized(vectors) {
    vectors.getOrPut(Triple(symbol, filled, weight)) {
        catalogVector(symbol, filled, weight)?.let { return@getOrPut it }
        val b = ImageVector.Builder("Podium${symbol.name}", 24.dp, 24.dp, 24f, 24f)
        val white = SolidColor(Color.White)
        val width = 1.7f + (weight.coerceIn(400,700) - 400) / 700f
        fun stroke(block: PathBuilder.() -> Unit) {
            b.path(fill = null, stroke = white, strokeLineWidth = width,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round, pathBuilder = block)
        }
        fun fill(block: PathBuilder.() -> Unit) { b.path(fill = white, pathBuilder = block) }
        fun knockout(block: PathBuilder.() -> Unit) { b.path(fill = white, pathFillType = PathFillType.EvenOdd, pathBuilder = block) }
        when (symbol) {
            PodiumSymbol.Radio -> {
                fill { circle(4f,12f,1.8f) }
                stroke {
                    moveTo(8f,8f); quadTo(12f,12f,8f,16f)
                    moveTo(12f,5f); quadTo(19f,12f,12f,19f)
                    moveTo(17f,2f); quadTo(26f,12f,17f,22f)
                }
            }
            PodiumSymbol.Autoplay -> stroke {
                moveTo(12f,12f); curveTo(4f,0f,-2f,16f,6f,17f); curveTo(9f,17f,11f,13f,12f,12f)
                curveTo(20f,0f,26f,16f,18f,17f); curveTo(15f,17f,13f,13f,12f,12f)
            }
            PodiumSymbol.Share -> {
                stroke { line(7f,11f,17f,5f); line(7f,13f,17f,19f) }
                fill { circle(5f,12f,3f); circle(19f,4f,3f); circle(19f,20f,3f) }
            }
            PodiumSymbol.Sleep -> fill { moveTo(16f,2f); curveTo(3f,-1f,-3f,17f,9f,22f); curveTo(15f,25f,22f,20f,23f,15f); curveTo(12f,20f,7f,8f,16f,2f); close() }
            PodiumSymbol.Credits -> { stroke { circle(12f,12f,9f); line(12f,11f,12f,17f) }; fill { circle(12f,6.7f,1f) } }
            PodiumSymbol.SuggestLess -> stroke { circle(12f,12f,9f); line(7f,12f,17f,12f) }

            PodiumSymbol.Add -> stroke { line(4f,12f,20f,12f); line(12f,4f,12f,20f) }
            PodiumSymbol.Folder -> stroke {
                moveTo(2.5f,8f); lineTo(2.5f,5f); quadTo(2.5f,3f,4.5f,3f)
                lineTo(9f,3f); lineTo(11.4f,6f); lineTo(19.5f,6f); quadTo(21.5f,6f,21.5f,8f)
                lineTo(21.5f,19f); quadTo(21.5f,21f,19.5f,21f); lineTo(4.5f,21f)
                quadTo(2.5f,21f,2.5f,19f); close(); line(2.5f,8f,21.5f,8f)
            }
            PodiumSymbol.CheckCircle -> stroke { circle(12f,12f,9.5f); moveTo(7.4f,12.2f); lineTo(10.7f,15.5f); lineTo(16.7f,8.9f) }
            PodiumSymbol.Square, PodiumSymbol.SquareCheck, PodiumSymbol.SquareMixed -> {
                stroke { roundRect(2.5f,2.5f,21.5f,21.5f,4f) }
                when (symbol) {
                    PodiumSymbol.SquareCheck -> stroke { moveTo(6.5f,12f); lineTo(10.3f,15.8f); lineTo(17.4f,8.5f) }
                    PodiumSymbol.SquareMixed -> stroke { line(7f,12f,17f,12f) }
                    else -> Unit
                }
            }
            PodiumSymbol.PortablePlayer -> {
                stroke {
                    roundRect(5.5f, 1.9f, 18.5f, 22.1f, 2.6f)
                    roundRect(8.3f, 5f, 15.7f, 9.8f, 1f)
                    circle(12f, 16.1f, 3.1f)
                }
                fill { circle(12f, 16.1f, .9f) }
            }
            PodiumSymbol.Home -> {
                val house: PathBuilder.() -> Unit = {
                    moveTo(3.1f,10.6f); lineTo(11.1f,3.4f); quadTo(12f,2.6f,12.9f,3.4f)
                    lineTo(21f,10.6f); lineTo(19.1f,10.6f); lineTo(19.1f,20.1f)
                    quadTo(19.1f,21f,18.2f,21f); lineTo(14.5f,21f); lineTo(14.5f,14f)
                    lineTo(9.5f,14f); lineTo(9.5f,21f); lineTo(5.8f,21f)
                    quadTo(4.9f,21f,4.9f,20.1f); lineTo(4.9f,10.6f); close()
                }
                if (filled) fill(house) else stroke(house)
            }
            PodiumSymbol.FastForward, PodiumSymbol.Rewind -> {
                val back = symbol == PodiumSymbol.Rewind
                fun x(v: Float) = if (back) 24f-v else v
                fill {
                    for (base in listOf(2.4f,12f)) {
                        moveTo(x(base+1f),5.1f); quadTo(x(base),4.4f,x(base),5.8f)
                        lineTo(x(base),18.2f); quadTo(x(base),19.6f,x(base+1f),18.9f)
                        lineTo(x(base+9.3f),12.8f); quadTo(x(base+10.2f),12f,x(base+9.3f),11.2f); close()
                    }
                }
            }
            PodiumSymbol.Retry -> {
                stroke {
                    moveTo(4f,10f); lineTo(4f,8f); quadTo(4f,5f,7f,5f); lineTo(20f,5f)
                    moveTo(17f,2f); lineTo(20f,5f); lineTo(17f,8f)
                    moveTo(20f,14f); lineTo(20f,16f); quadTo(20f,19f,17f,19f); lineTo(4f,19f)
                    moveTo(7f,16f); lineTo(4f,19f); lineTo(7f,22f)
                }
            }
            PodiumSymbol.ListOrder -> {
                stroke { line(8.2f,5.5f,21f,5.5f); line(8.2f,12f,21f,12f); line(8.2f,18.5f,21f,18.5f) }
                fill { for (y in listOf(5.5f,12f,18.5f)) circle(3.2f,y,1.2f) }
            }
            PodiumSymbol.Vinyl -> { stroke { circle(12f,12f,9f); circle(12f,12f,3.8f) }; fill { circle(12f,12f,1f) } }
            PodiumSymbol.Library -> {
                stroke { moveTo(18f,3.5f); lineTo(6f,3.5f); quadTo(4.5f,3.5f,4.5f,5f); lineTo(4.5f,18f)
                    moveTo(15f,1f); lineTo(3f,1f); quadTo(2f,1f,2f,2f); lineTo(2f,15f) }
                val mark: PathBuilder.() -> Unit = {
                    ellipse(13f,17.5f,2.2f,1.7f); moveTo(14f,17.5f); lineTo(14f,10f)
                    lineTo(18.5f,9f); lineTo(18.5f,12f); lineTo(15.6f,12.7f); lineTo(15.6f,17.1f); close()
                }
                if (filled) knockout { roundRect(8f,6f,21.5f,22f,2f); mark() }
                else { stroke { roundRect(8f,6f,21.5f,22f,2f) }; fill(mark) }
            }
            PodiumSymbol.Image -> { stroke { roundRect(3f,3f,21f,21f,2f); moveTo(4f,18f); lineTo(10f,12f); lineTo(14f,16f); lineTo(17f,13f); lineTo(21f,17f) }; fill { circle(16f,8f,1.6f) } }
            PodiumSymbol.Sparkle -> stroke { moveTo(12f,2f); curveTo(13f,9f,15f,11f,22f,12f); curveTo(15f,13f,13f,15f,12f,22f)
                curveTo(11f,15f,9f,13f,2f,12f); curveTo(9f,11f,11f,9f,12f,2f); close() }
            PodiumSymbol.Contrast -> {
                stroke { circle(12f,12f,9f) }
                fill { moveTo(12f,3f); curveTo(24f,3f,24f,21f,12f,21f); close() }
            }
            PodiumSymbol.KeyboardHide -> {
                stroke { roundRect(2f,3f,22f,15.5f,1.6f); line(8f,18.8f,12f,22f); line(12f,22f,16f,18.8f); line(7f,12.6f,17f,12.6f) }
                fill { repeat(2) { y -> repeat(5) { x -> circle(5f+x*3.5f,6f+y*3.5f,0.6f) } } }
            }
            else -> error("Missing vector for ${symbol.name}")
        }
        b.build()
    }
}

private fun PathBuilder.line(x1: Float,y1: Float,x2: Float,y2: Float) { moveTo(x1,y1); lineTo(x2,y2) }
private fun PathBuilder.circle(x: Float,y: Float,r: Float) = ellipse(x,y,r,r)
private fun PathBuilder.ellipse(x: Float,y: Float,rx: Float,ry: Float) {
    val k=0.55228475f
    moveTo(x+rx,y); curveTo(x+rx,y+k*ry,x+k*rx,y+ry,x,y+ry)
    curveTo(x-k*rx,y+ry,x-rx,y+k*ry,x-rx,y); curveTo(x-rx,y-k*ry,x-k*rx,y-ry,x,y-ry)
    curveTo(x+k*rx,y-ry,x+rx,y-k*ry,x+rx,y); close()
}
private fun PathBuilder.roundRect(l: Float,t: Float,r: Float,b: Float,radius: Float) {
    moveTo(l+radius,t); lineTo(r-radius,t); quadTo(r,t,r,t+radius); lineTo(r,b-radius)
    quadTo(r,b,r-radius,b); lineTo(l+radius,b); quadTo(l,b,l,b-radius); lineTo(l,t+radius); quadTo(l,t,l+radius,t); close()
}
