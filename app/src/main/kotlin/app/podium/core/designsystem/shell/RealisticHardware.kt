package app.podium.core.designsystem.shell

import android.graphics.Bitmap
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.random.Random

// Opposing highlights and shadows on the edges of tiny pits model bead-blasted metal.
private val BeadTile by lazy {
    val side = 192
    val random = Random(807)
    val relief = FloatArray(side * side) { random.nextFloat() * random.nextFloat() }
    val pixels = IntArray(relief.size) { i ->
        val x = i % side
        val y = i / side
        val opposite = ((y + 1) % side) * side + (x + 1) % side
        val slope = relief[i] - relief[opposite]
        ((abs(slope) * 104).toInt() shl 24) or if (slope > 0f) 0xFFFFFF else 0
    }
    Bitmap.createBitmap(pixels, side, side, Bitmap.Config.ARGB_8888).asImageBitmap()
}

private fun beadBrush() = ShaderBrush(ImageShader(BeadTile, TileMode.Repeated, TileMode.Repeated))

/** Contact shadow and opposing bevel lights fitted to the existing outline. */
@Composable
internal fun Modifier.realisticRim(shape: Shape, inset: Boolean, material: Color = Color(0xFF55575C)): Modifier {
    if (LocalShellRendering.current != ShellRendering.REALISTIC) return this
    return drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val lit = lerp(material, Color.White, .48f)
        val bevel = Brush.linearGradient(
            0f to lit.copy(alpha = if (inset) .52f else .73f),
            .29f to lit.copy(alpha = .30f),
            .54f to Color.Black.copy(alpha = .26f),
            .83f to Color.Black.copy(alpha = .52f),
            1f to lit.copy(alpha = .38f),
            end = Offset(size.width * .62f, size.height),
        )
        val seam = Brush.verticalGradient(listOf(Color.Black.copy(alpha = .8f), Color.Black.copy(alpha = .42f)))
        onDrawWithContent {
            // Multiple narrow strokes fade out of the joint without a large shadow layer.
            drawOutline(outline, Color.Black.copy(alpha = .08f), style = Stroke(7.dp.toPx()))
            drawOutline(outline, Color.Black.copy(alpha = .14f), style = Stroke(4.dp.toPx()))
            drawOutline(outline, seam, style = Stroke(2.8.dp.toPx()))
            drawContent()
            drawOutline(outline, bevel, style = Stroke(1.45.dp.toPx()))
        }
    }
}

/** Solid, separately lit face for the wheel and its mechanical keys. */
@Composable
internal fun Modifier.realisticDisc(base: Color, texture: Float, pressed: Boolean = false): Modifier =
    realisticRim(CircleShape, inset = false, material = base).drawWithCache {
        val centerLight = Offset(size.width * .31f, size.height * .22f)
        val face = Brush.radialGradient(
            listOf(lerp(base, Color.White, .16f), base, lerp(base, Color.Black, .26f)),
            centerLight, size.minDimension * .87f,
        )
        val shoulder = Brush.verticalGradient(listOf(
            lerp(base, Color.White, .42f).copy(alpha = .33f), Color.Transparent, Color.Black.copy(alpha = .34f),
        ))
        val grain = beadBrush()
        val radius = size.minDimension / 2f
        onDrawBehind {
            drawCircle(face)
            drawCircle(grain, radius, alpha = texture.coerceIn(0f, 1f))
            drawCircle(shoulder, radius - 1.2.dp.toPx(), style = Stroke(1.1.dp.toPx()))
            if (pressed) drawCircle(Color.Black.copy(alpha = .14f))
        }
    }

@Composable
fun Modifier.realisticBody(palette: ShellPalette): Modifier {
    if (LocalShellRendering.current != ShellRendering.REALISTIC) return this
    return drawWithCache {
        val grain = beadBrush()
        val light = Brush.radialGradient(
            listOf(Color.White.copy(alpha = if (palette.isLight) .24f else .12f), Color.Transparent),
            center = Offset(size.width * .13f, size.height * .29f), radius = size.maxDimension * .62f,
        )
        val falloff = Brush.linearGradient(
            .26f to Color.Transparent, 1f to Color.Black.copy(alpha = if (palette.isLight) .24f else .31f),
        )
        // Draw perpendicular falloff from the actual window edges. Android supplies the final
        // corner mask, so there's no second corner with its own radius or a line to be cut by it.
        val sideWidth = (size.width * .03f).coerceIn(1f, 13.dp.toPx())
        val endDepth = (size.height * .016f).coerceIn(1f, 13.dp.toPx())
        val basis = if (palette.isGlass) Color(0xFF66686D) else palette.bodyTop
        val highlight = lerp(basis, Color.White, .30f)
        val contact = Color.Black.copy(alpha = if (palette.isLight) .13f else .24f)
        val left = Brush.horizontalGradient(
            0f to contact, .32f to highlight.copy(alpha = .15f),
            .66f to highlight.copy(alpha = .065f), 1f to Color.Transparent,
            startX = 0f, endX = sideWidth,
        )
        val right = Brush.horizontalGradient(
            listOf(Color.Transparent, Color.Black.copy(alpha = .065f), contact),
            startX = size.width - sideWidth, endX = size.width,
        )
        val top = Brush.verticalGradient(
            0f to contact.copy(alpha = .08f), .32f to highlight.copy(alpha = .13f),
            1f to Color.Transparent, startY = 0f, endY = endDepth,
        )
        val bottom = Brush.verticalGradient(
            listOf(Color.Transparent, Color.Black.copy(alpha = .08f), contact),
            startY = size.height - endDepth, endY = size.height,
        )
        onDrawWithContent {
            drawContent()
            drawRect(light)
            drawRect(falloff)
            drawRect(grain, alpha = (.30f + palette.grain * .25f).coerceIn(0f, 1f))
            drawRect(left, size = Size(sideWidth, size.height))
            drawRect(right, topLeft = Offset(size.width - sideWidth, 0f), size = Size(sideWidth, size.height))
            drawRect(top, size = Size(size.width, endDepth))
            drawRect(bottom, topLeft = Offset(0f, size.height - endDepth), size = Size(size.width, endDepth))
        }
    }
}

/** An inset seat with a satin face. The separate glass layer fits over the existing LCD opening. */
internal fun Modifier.realisticVolumeHousing(palette: ShellPalette): Modifier = drawWithCache {
    val body = if (palette.isGlass) Color(0xFF44464C) else palette.controlFace
    val rim = Brush.verticalGradient(listOf(
        lerp(body, Color.Black, .54f), lerp(body, Color.Black, .18f), lerp(body, Color.White, .21f),
    ))
    val face = Brush.verticalGradient(
        0f to lerp(body, Color.White, .12f), .42f to body, 1f to lerp(body, Color.Black, .19f),
    )
    val grain = beadBrush()
    val seat = .9.dp.toPx()
    val radius = CornerRadius(size.height / 2f)
    val faceRadius = CornerRadius((radius.x - seat).coerceAtLeast(0f))
    val faceSize = Size((size.width - seat * 2f).coerceAtLeast(0f), size.height - seat * 2f)
    onDrawBehind {
        drawRoundRect(Color.Black.copy(alpha = .17f), Offset(0f, .85.dp.toPx()), size, radius)
        drawRoundRect(rim, cornerRadius = radius)
        drawRoundRect(face, Offset(seat, seat), faceSize, faceRadius)
        drawRoundRect(grain, Offset(seat, seat), faceSize, faceRadius, alpha = .30f + palette.grain * .20f)
    }
}

internal fun Modifier.realisticVolumeGlass(ink: Color, illumination: Float): Modifier = drawWithCache {
    val lip = Brush.verticalGradient(listOf(Color(0xFF080B0F), Color(0xFF262F36), Color(0xFF525A61)))
    val glass = Brush.verticalGradient(listOf(
        Color(0xFF080C10), lerp(Color(0xFF101519), ink, .045f + illumination * .058f), Color(0xFF090D11),
    ))
    val reflected = Brush.linearGradient(
        0f to Color(0x176B8795), .55f to Color.Transparent, end = Offset(size.width * .72f, size.height),
    )
    val outer = CornerRadius(4.dp.toPx())
    val inset = 1.25.dp.toPx()
    val panel = Size((size.width - 2 * inset).coerceAtLeast(0f), size.height - 2 * inset)
    val panelRadius = CornerRadius(outer.x - inset)
    onDrawBehind {
        drawRoundRect(Color.Black.copy(alpha = .31f), Offset(0f, .52.dp.toPx()), size, outer)
        drawRoundRect(lip, cornerRadius = outer)
        drawRoundRect(glass, Offset(inset, inset), panel, panelRadius)
        drawRoundRect(reflected, Offset(inset, inset), panel, panelRadius)
    }
}

internal fun DrawScope.drawRealisticVolumeSlider(value: Float, face: Color) {
    val y = size.height / 2
    val h = 8.dp.toPx()
    val radius = CornerRadius(h / 2f)
    val slot = Size(size.width, h)
    val slotTop = Offset(0f, y - h / 2f)
    val rim = Brush.verticalGradient(
        listOf(lerp(face, Color.Black, .52f), lerp(face, Color.Black, .27f), lerp(face, Color.White, .18f)),
        startY = slotTop.y, endY = slotTop.y + h,
    )
    drawRoundRect(rim, slotTop, slot, radius)
    val inset = .75.dp.toPx()
    drawRoundRect(Color(0xFF161A1E), slotTop + Offset(inset, inset),
        Size((size.width - 2 * inset).coerceAtLeast(0f), h - 2 * inset), CornerRadius(radius.x - inset))
    val w = size.width * .20f
    val x = (size.width - w) * value
    val travel = 1.dp.toPx()
    val thumb = Size(w, h + 2 * travel)
    val top = y - thumb.height / 2f
    val shoulder = Brush.verticalGradient(
        listOf(lerp(face, Color.White, .25f), face, lerp(face, Color.Black, .28f)),
        startY = top, endY = top + thumb.height,
    )
    drawRoundRect(Color.Black.copy(alpha = .42f), Offset(x, top + travel), thumb, radius)
    drawRoundRect(shoulder, Offset(x, top), thumb, radius)
    val grip = lerp(face, Color.Black, .28f)
    for (i in -1..1) {
        val gx = x + w / 2 + i * 2.dp.toPx()
        drawLine(grip.copy(alpha = .50f), Offset(gx, y - 1.5.dp.toPx()), Offset(gx, y + 1.5.dp.toPx()), .55.dp.toPx())
    }
}
