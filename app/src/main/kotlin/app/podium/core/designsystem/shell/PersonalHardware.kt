package app.podium.core.designsystem.shell

import kotlin.math.roundToInt

import app.podium.core.designsystem.i18n.LocalAppLanguage

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import app.podium.core.designsystem.theme.PodiumMotion
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mochyy.mochymusic.R
import app.podium.core.designsystem.glass.GlassMaterial
import app.podium.core.designsystem.glass.glass
import app.podium.core.designsystem.theme.PodiumTheme
import app.podium.core.designsystem.tonal.AlbumTone
import app.podium.core.designsystem.tonal.LocalAlbumTone
import app.podium.core.designsystem.symbol.PodiumSymbol
import app.podium.core.designsystem.symbol.Symbol

/** Hardware keeps the base light of its material. A display supplies its own album tone inside this boundary. */
@Composable
fun DeviceHardware(content: @Composable () -> Unit) {
    val neutral = remember { AlbumTone() }
    CompositionLocalProvider(LocalAlbumTone provides neutral, content = content)
}

/** Neutral aluminium outside the display; artwork colours remain inside it. */
val SatinShellPalette = ShellPalette(
    isGlass = false, isLight = true,
    bodyTop = Color(0xFF949698), bodyBottom = Color(0xFF737678),
    ring = Color(0xFF37393B), ringRim = Color(0xFF51565A),
    center = Color(0xFF878A8C), legend = Color(0xFFF1F1EF),
    pressShade = Color.Black.copy(alpha = 0.18f), grain = 0.07f,
    brushedAluminum = true, glitterLight = Color(0xFFC9CCD0), glitterDark = Color.Black,
)

@Composable
fun SatinDeviceBody(modifier: Modifier = Modifier, palette: ShellPalette = SatinShellPalette) {
    Box(modifier.drawWithCache {
        val light = Brush.verticalGradient(listOf(SatinShellPalette.bodyTop, Color(0xFF86898B), SatinShellPalette.bodyBottom))
        val brushed = ShaderBrush(ImageShader(BrushedTile, TileMode.Repeated, TileMode.Repeated))
        onDrawBehind {
            drawRect(light)
            drawRect(brushed, alpha = 0.035f + palette.grain * 0.06f)
            drawRect(Brush.horizontalGradient(listOf(Color.White.copy(alpha = 0.05f), Color.Transparent, Color.Black.copy(alpha = 0.05f))))
        }
    }.glitter(palette.glitter, palette.glitterLight, palette.glitterDark))
}

private enum class CaseLettering(val label: String, val drawable: Int, val width: Dp, val height: Dp) {
    Signature("JOSI WAV", R.drawable.podium_case_signature, 74.dp, 15.dp),
    Wordmark("OPUS", R.drawable.podium_case_wordmark, 81.dp, 17.dp),
}

@Composable
private fun Engraving(lettering: CaseLettering, palette: ShellPalette, modifier: Modifier = Modifier) {
    val ink = when {
        palette.brushedAluminum -> Color(0xFF505457)
        palette.isGlass -> PodiumTheme.colors.labelSecondary
        else -> palette.bodyLegend
    }
    if (lettering == CaseLettering.Signature || LocalShellRendering.current == ShellRendering.REALISTIC) {
        SignatureEngraving(palette, ink, modifier, lettering)
        return
    }
    val painter = painterResource(lettering.drawable)
    Canvas(modifier.size(lettering.width, lettering.height).semantics { contentDescription = lettering.label }) {
        with(painter) {
            draw(size, colorFilter = ColorFilter.tint(ink))
        }
    }
}

/** All cut-wall strips stay INSIDE the glyphs; no offset shadow reaches the case. */
@Composable
private fun SignatureEngraving(palette: ShellPalette, baseInk: Color, modifier: Modifier, lettering: CaseLettering = CaseLettering.Signature) {
    val realistic = LocalShellRendering.current == ShellRendering.REALISTIC
    val vector = ImageVector.vectorResource(lettering.drawable)
    val outline = remember(vector) {
        Path().apply { for (i in 0 until vector.root.size) { (vector.root[i] as? VectorPath)?.let { addPath(PathParser().addPathNodes(it.pathData).toPath()) } } }
    }
    // The original aluminium legend is too close to its mid-grey case for this small inscription.
    // Deepen only this cut, retaining the finish's own neutral hue and all other hardware colours.
    val ink = if (palette.brushedAluminum) lerp(palette.bodyBottom, Color.Black, 0.8f) else baseInk
    val lightInk = ink.luminance() >= 0.4f
    val shadow = lerp(ink, Color.Black, if (lightInk) 0.65f else 0.82f)
    val softShadow = lerp(ink, Color.Black, if (lightInk) 0.26f else 0.38f)
    val catchLight = if (palette.isGlass) Color.White else lerp(palette.bodyTop, Color.White, 0.75f)
    val highlight = lerp(ink, catchLight, if (lightInk) 0.42f else 0.60f)
    Spacer(modifier.size(lettering.width, lettering.height)
        .semantics { contentDescription = lettering.label }
        .drawWithCache {
            val face = Path().apply {
                addPath(outline)
                transform(Matrix().apply { scale(size.width / vector.viewportWidth, size.height / vector.viewportHeight) })
            }
            // A softly shaded inner wall followed by a narrow contact shadow reads as a shallow
            // recess even on pale lettering. Keep the lower catch-light thinner than that wall.
            val depth = (if (realistic) 1.10.dp else 0.70.dp).toPx()
            val topEdge = Path.combine(PathOperation.Difference, face,
                Path().apply { addPath(face, Offset(0f, depth)) })
            val contactEdge = Path.combine(PathOperation.Difference, face,
                Path().apply { addPath(face, Offset(0f, 0.28.dp.toPx())) })
            val bottomEdge = Path.combine(PathOperation.Difference, face,
                Path().apply { addPath(face, Offset(0f, -(if (realistic) 0.55.dp else 0.42.dp).toPx())) })
            onDrawBehind {
                drawPath(face, ink)
                drawPath(topEdge, softShadow)
                drawPath(contactEdge, shadow)
                drawPath(bottomEdge, highlight)
            }
        })
}

/** Keeps the existing display and Wheel sizes. Very short windows scroll rather than shrink them. */
@Composable
internal fun PersonalDeviceLayout(
    width: Dp, height: Dp, diameter: Dp, wheelHeight: Dp, windowHeight: Dp,
    screen: @Composable BoxScope.() -> Unit,
    wheel: @Composable (Dp) -> Unit,
    power: @Composable () -> Unit,
    connectivity: @Composable () -> Unit = {},
    indicators: @Composable () -> Unit,
    output: (@Composable () -> Unit)?,
    volume: (@Composable () -> Unit)?,
    outputReveal: Float,
    volumeReveal: Float,
    volumePosition: VolumeControlPosition,
    accessoriesVisible: Boolean,
    palette: ShellPalette,
    surface: ShellSurface? = null,
) {
    val occupied = height + wheelHeight + 88.dp + 48.dp * outputReveal + 52.dp * volumeReveal
    val spare = (windowHeight - occupied).coerceAtLeast(0.dp)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(4.dp + spare * 0.4f))
        HardwareReveal(outputReveal, output) { surface?.bounds(ShellSurface.Part.OUTPUT) ?: Modifier }
        Spacer(Modifier.height(8.dp * outputReveal))
        VirtualScreen(Modifier.size(width, height).then(surface?.bounds(ShellSurface.Part.DISPLAY) ?: Modifier), content = screen)
        if (volumePosition == VolumeControlPosition.ABOVE_WHEEL) {
            Spacer(Modifier.height(12.dp * volumeReveal))
            HardwareReveal(volumeReveal, volume)
        }
        Box(Modifier.fillMaxWidth().height(40.dp), contentAlignment = Alignment.Center) { Engraving(CaseLettering.Signature, palette, surface?.bounds(ShellSurface.Part.SIGNATURE) ?: Modifier) }
        Box(Modifier.fillMaxWidth().height(wheelHeight)) {
            Box(Modifier.align(Alignment.Center).then(surface?.bounds(ShellSurface.Part.WHEEL) ?: Modifier)) { wheel(diameter) }
            Box(Modifier.align(Alignment.TopEnd).padding(end = 8.dp)) {
                HardwareAccessory(accessoriesVisible) {
                    Column(surface?.bounds(ShellSurface.Part.ACCESSORIES) ?: Modifier) { power(); Spacer(Modifier.height(4.dp)); connectivity() }
                }
            }
        }
        if (volumePosition == VolumeControlPosition.BELOW_WHEEL) {
            Spacer(Modifier.height(12.dp * volumeReveal))
            HardwareReveal(volumeReveal, volume)
        }
        Box(Modifier.fillMaxWidth().height(40.dp)) {
            Engraving(CaseLettering.Wordmark, palette, Modifier.align(Alignment.Center).then(surface?.bounds(ShellSurface.Part.WORDMARK) ?: Modifier))
            Box(Modifier.align(Alignment.CenterStart).padding(start = 12.dp)) { HardwareAccessory(accessoriesVisible) { Box(surface?.bounds(ShellSurface.Part.INDICATORS) ?: Modifier) { indicators() } } }
        }
        Spacer(Modifier.height(4.dp + spare * 0.6f))
    }
}

/** The original keyboard handover keeps the power button and indicator lights out of reach. */
@Composable
private fun HardwareAccessory(visible: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(visible, enter = fadeIn(tween(220, delayMillis = 120)), exit = fadeOut(tween(120))) { content() }
}

/** Collapse the occupied height and slide the unscaled control; fully hidden controls have no hit target or semantics. */
@Composable
private fun HardwareReveal(
    reveal: Float,
    content: (@Composable () -> Unit)?,
    bounds: @Composable () -> Modifier = { Modifier },
) {
    if (content == null || reveal <= 0f) return
    Box(Modifier.fillMaxWidth().height(40.dp * reveal).clipToBounds().then(bounds()).graphicsLayer {
        alpha = reveal
        translationY = (1f - reveal) * 8.dp.toPx()
    }, contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxWidth().requiredHeight(40.dp), contentAlignment = Alignment.Center) { content() }
    }
}

private fun Modifier.recessedHardware() =
    background(Brush.verticalGradient(listOf(Color(0xFF424547), Color(0xFF535658))), RoundedCornerShape(24.dp))
        .border(1.dp, Brush.verticalGradient(listOf(Color(0xFF292C2E), Color(0xFFBCBEC0))), RoundedCornerShape(24.dp))

@Composable
private fun Modifier.hardwareSurface(palette: ShellPalette): Modifier = when {
    palette.brushedAluminum -> recessedHardware()
    palette.isGlass -> glass(GlassMaterial.Control, RoundedCornerShape(24.dp))
    else -> background(Brush.verticalGradient(listOf(
        androidx.compose.ui.graphics.lerp(palette.controlFace, Color.White, 0.08f),
        androidx.compose.ui.graphics.lerp(palette.controlFace, Color.Black, 0.08f))), RoundedCornerShape(24.dp))
        .border(1.dp, palette.controlRim, RoundedCornerShape(24.dp))
}

@Composable
private fun hardwareInk(palette: ShellPalette): Color = if (palette.isGlass) PodiumTheme.colors.labelPrimary else palette.controlInk

@Composable
fun AudioOutputSelector(name: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    palette: ShellPalette = SatinShellPalette, symbol: PodiumSymbol = PodiumSymbol.Headphones, accent: Color = Color.Unspecified) {
    val copyLanguage = LocalAppLanguage.current
    val ink = hardwareInk(palette)
    val tint = if (accent == Color.Unspecified) ink else accent
    Row(modifier.fillMaxWidth(0.7f).height(40.dp).hardwareSurface(palette)
        .clickable(role = Role.Button, onClickLabel = copyLanguage.text("Elegir salida de audio"), onClick = onClick)
        .semantics(mergeDescendants = true) { contentDescription = copyLanguage.text("Salida de audio: $name") }
        .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        Symbol(symbol, tint, size = 17.dp)
        Spacer(Modifier.width(10.dp))
        BasicText(name, Modifier.weight(1f, fill = false), style = TextStyle(color = ink, fontSize = 12.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.width(10.dp))
        Symbol(PodiumSymbol.ChevronRight, ink, Modifier.graphicsLayer { rotationZ = 90f }, size = 16.dp)
    }
}

@Composable
fun MediaVolumeControl(fraction: Float, enabled: Boolean, onChange: (Float) -> Unit, modifier: Modifier = Modifier, accent: Color = Color.Unspecified, palette: ShellPalette = SatinShellPalette,
    onInteraction: (Boolean) -> Unit = {},
    design: VolumeControlDesign = VolumeControlDesign.CAPSULE, active: Boolean = true,
    digitalStyle: DigitalVolumeStyle = DigitalVolumeStyle.RETRO_LCD, indicatorArgb: Int? = null,
    illumination: Float = 0.45f, idleOpacity: Float = 0.20f) {
    val copyLanguage = LocalAppLanguage.current
    val ink = hardwareInk(palette)
    val rawTint = if (design == VolumeControlDesign.CAPSULE && indicatorArgb != null) Color(indicatorArgb) else if (accent == Color.Unspecified) ink else accent
    val capsule = design == VolumeControlDesign.CAPSULE
    val lcd = capsule && digitalStyle == DigitalVolumeStyle.RETRO_LCD
    val tint = if (lcd && indicatorArgb == null && rawTint.luminance() < 0.35f)
        androidx.compose.ui.graphics.lerp(rawTint, Color.White, 0.55f) else rawTint
    val idle = idleOpacity.coerceIn(0.08f, 1f)
    val light = illumination.coerceIn(0f, 1f)
    val clarity by animateFloatAsState(if (active || !capsule) 1f else 0f,
        tween(if (PodiumTheme.motion.reduced) 0 else 260, easing = PodiumMotion.Standard), label = "volumeClarity")
    val current by rememberUpdatedState(onChange)
    val interacting by rememberUpdatedState(onInteraction)
    val currentCapsule by rememberUpdatedState(capsule)
    val value = fraction.coerceIn(0f, 1f)
    fun at(x: Float, width: Int): Float = if (currentCapsule) (x / width.coerceAtLeast(1)).coerceIn(0f, 1f)
        else ((x - width * 0.1f) / (width * 0.8f).coerceAtLeast(1f)).coerceIn(0f, 1f)
    val realistic = LocalShellRendering.current == ShellRendering.REALISTIC
    val housing = when {
        !capsule -> Modifier
        realistic -> Modifier.realisticVolumeHousing(palette)
        else -> Modifier.hardwareSurface(palette)
    }
    val iconShadow = if (realistic) with(LocalDensity.current) {
        Shadow(Color.Black.copy(alpha = .30f), Offset(0f, .55.dp.toPx()), .9.dp.toPx())
    } else null
    Box(modifier.fillMaxWidth(0.84f).height(40.dp).then(housing)) {
    if (lcd) {
        val window = Modifier.matchParentSize().padding(horizontal = 33.dp, vertical = 8.dp)
        Box(if (realistic) window.realisticVolumeGlass(tint, light) else window.drawBehind {
            drawRoundRect(lerp(palette.controlFace, Color.Black, 0.80f), cornerRadius = CornerRadius(3.dp.toPx()))
            drawRoundRect(tint.copy(alpha = 0.025f + light * 0.09f), cornerRadius = CornerRadius(3.dp.toPx()))
            drawRoundRect(tint.copy(alpha = .25f), cornerRadius = CornerRadius(3.dp.toPx()),
                style = androidx.compose.ui.graphics.drawscope.Stroke(0.5.dp.toPx()))
        })
    }
    Row(Modifier.fillMaxSize().then(if (capsule) Modifier.graphicsLayer { alpha = idle + (1f - idle) * clarity } else Modifier).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Symbol(PodiumSymbol.VolumeDown, ink, size = 17.dp, shadow = iconShadow)
        Box(Modifier.weight(1f).fillMaxHeight().padding(horizontal = 8.dp)
            .then(if (!enabled) Modifier else Modifier.pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    interacting(true)
                    try {
                        current(at(down.position.x, size.width))
                        down.consume()
                        do {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (change.position != change.previousPosition) {
                                current(at(change.position.x, size.width))
                                change.consume()
                            }
                        } while (change.pressed)
                    } finally {
                        interacting(false)
                    }
                }
            })
            .semantics {
                contentDescription = copyLanguage.text("Volumen de medios")
                progressBarRangeInfo = ProgressBarRangeInfo(value, 0f..1f)
                stateDescription = if (enabled) "${(value * 100).roundToInt()} %" else copyLanguage.text("Volumen fijo")
                if (enabled) setProgress { current(it.coerceIn(0f, 1f)); true } else disabled()
            }.drawBehind {
                val y = size.height / 2
                if (lcd) {
                    // A fixed-volume route still needs a readable level on the dark LCD panel.
                    drawLcdVolume(value, tint, light)
                } else if (capsule) {
                    val x = size.width * value
                    // A manual pale colour keeps its hue, with a thin contrasting casing on light bodies.
                    if (indicatorArgb != null && palette.isLight) drawLine(ink.copy(alpha = 0.60f), Offset(0f,y), Offset(x,y), 5.dp.toPx(), StrokeCap.Round)
                    if (light > 0f) drawLine(tint.copy(alpha = light * 0.16f), Offset(0f, y), Offset(x, y), 8.dp.toPx(), StrokeCap.Round)
                    drawLine(ink.copy(alpha = 0.28f), Offset(0f, y), Offset(size.width, y), 3.dp.toPx(), StrokeCap.Round)
                    drawLine(if (enabled) tint else ink, Offset(0f, y), Offset(x, y), 3.dp.toPx(), StrokeCap.Round)
                    drawCircle(ink, 4.5.dp.toPx(), Offset(x, y))
                    drawCircle(if (enabled) tint else ink, 3.5.dp.toPx(), Offset(x, y))
                } else if (realistic) {
                    drawRealisticVolumeSlider(value, if (palette.isGlass) Color(0xFF737980) else palette.sliderFace)
                } else {
                    val h = 8.dp.toPx()
                    val radius = CornerRadius(h / 2)
                    drawRoundRect(Color.Black.copy(alpha = 0.65f), Offset(0f, y - h / 2), Size(size.width, h), radius)
                    drawRoundRect(ink.copy(alpha = .28f), Offset(0f, y - h / 2), Size(size.width, h), radius, style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
                    val w = size.width * 0.2f
                    val x = (size.width - w) * value
                    val face = if (palette.isGlass) Color(0xFF737980) else palette.sliderFace
                    drawRoundRect(Color.Black.copy(alpha = 0.6f), Offset(x, y - h / 2 + 2.dp.toPx()), Size(w, h + 2.dp.toPx()), radius)
                    drawRoundRect(Brush.verticalGradient(listOf(androidx.compose.ui.graphics.lerp(face, Color.White, .28f), face), startY = y - h, endY = y + h), Offset(x, y - h / 2 - 1.dp.toPx()), Size(w, h + 2.dp.toPx()), radius)
                    drawRoundRect(ink.copy(alpha = 0.4f), Offset(x, y - h / 2 - 1.dp.toPx()), Size(w, h + 2.dp.toPx()), radius, style = androidx.compose.ui.graphics.drawscope.Stroke(0.5.dp.toPx()))
                }
            })
        Symbol(PodiumSymbol.VolumeUp, ink, size = 18.dp, shadow = iconShadow)
    }
}
}
