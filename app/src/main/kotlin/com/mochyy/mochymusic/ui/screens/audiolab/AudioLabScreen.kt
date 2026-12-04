// audio lab home: big cards for the equalizer and effects, shorter ones for quality and transitions, each drawing shows its state

package com.mochyy.mochymusic.ui.screens.audiolab

import com.mochyy.mochymusic.ui.theme.opusColor
import com.mochyy.mochymusic.ui.theme.OpusSecondaryForeground
import com.mochyy.mochymusic.ui.theme.OpusForeground
import com.mochyy.mochymusic.ui.theme.OpusDivider
import com.mochyy.mochymusic.ui.theme.OpusPanel
import com.mochyy.mochymusic.ui.theme.OpusPage
import com.mochyy.mochymusic.ui.utils.stableStatusBarsPadding
import com.mochyy.mochymusic.LocalPlayerAwareWindowInsets
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.unit.em
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.constants.AudioQuality
import com.mochyy.mochymusic.constants.AudioQualityKey
import com.mochyy.mochymusic.constants.CrossmixMode
import com.mochyy.mochymusic.constants.CrossmixModeKey
import com.mochyy.mochymusic.constants.DefaultTransitionMode
import com.mochyy.mochymusic.eq.EqPresets
import com.mochyy.mochymusic.eq.EqSettings
import com.mochyy.mochymusic.playback.audio.AudioOutputs
import com.mochyy.mochymusic.ui.component.damageBoundary
import com.mochyy.mochymusic.ui.component.pressBounce
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.utils.rememberEnumPreference
import com.mochyy.mochymusic.utils.rememberPreference
import com.mochyy.mochymusic.viewmodels.AudioLabViewModel
import kotlin.math.roundToInt
import kotlin.math.sin

private val Sketch: Color
    @Composable get() = opusColor(Color(0xFF99999F), Color(0xFF5F6168))

@Composable
fun AudioLabScreen(
    navController: NavController,
    viewModel: AudioLabViewModel = hiltViewModel(),
) {
    val eq by viewModel.eq.collectAsState()
    val presets by viewModel.presets.collectAsState()
    val reverb by viewModel.reverb.collectAsState()
    val loudness by viewModel.loudness.collectAsState()
    val spatial by viewModel.spatial.collectAsState()
    val eightD by viewModel.eightD.collectAsState()
    val playback by viewModel.playback.collectAsState()
    val volume by viewModel.volume.collectAsState()
    val (quality) = rememberEnumPreference(AudioQualityKey, defaultValue = AudioQuality.AUTO)
    val order by viewModel.sources.order.collectAsState()
    val modules by viewModel.sources.entries.collectAsState()
    val youTubeOn by viewModel.sources.youTubeEnabled.collectAsState()
    androidx.compose.runtime.LaunchedEffect(Unit) { viewModel.sources.refresh() }
    // whichever provider plays first sets what "quality" means
    val firstProvider = order.firstOrNull { id ->
        if (id == com.mochyy.mochymusic.modules.SourceModules.YouTubeId) youTubeOn
        else modules.any { it.module.info.id == id && it.enabled && it.account is com.mochyy.mochymusic.module.AccountState.SignedIn }
    }
    val (mode) = rememberEnumPreference(CrossmixModeKey, defaultValue = DefaultTransitionMode)

    val stage by viewModel.stage.collectAsState()
    val effects = activeEffects(reverb, loudness, spatial, eightD, playback, volume, stage)

    val bottom = LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding()
    val scroller = rememberScrollState()
    Column(Modifier.fillMaxSize().background(OpusPage).stableStatusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).heightIn(min = 42.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            LabBackButton(onBack = { navController.navigateUp() })
            Text(stringResource(R.string.opus_audio_lab), color = OpusForeground, fontWeight = FontWeight.Bold, fontSize = 22.sp)
        }
        HorizontalDivider(Modifier.padding(horizontal = 18.dp), color = OpusDivider)
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 680.dp).fillMaxWidth().verticalScroll(scroller)
                    .padding(start = 18.dp, end = 18.dp, top = 8.dp, bottom = bottom + 20.dp),
            ) {
                val equalizer: @Composable (Modifier) -> Unit = { modifier ->
                    BigHubCard(
                        title = stringResource(R.string.lab_equalizer),
                        status = equalizerStatus(eq, presets.associate { it.id to it.name }),
                        on = eq.enabled,
                        onClick = { navController.navigate("equalizer") },
                        modifier = modifier,
                    ) { EqualizerSketch(eq) }
                }
                val effect: @Composable (Modifier) -> Unit = { modifier ->
                    BigHubCard(
                        title = stringResource(R.string.lab_audio_effect),
                        status = effectsStatus(effects),
                        on = effects.isNotEmpty(),
                        onClick = { navController.navigate("audio_fx") },
                        modifier = modifier,
                    ) { FxSketch(active = effects.isNotEmpty()) }
                }
                val qualityCard: @Composable (Modifier) -> Unit = { modifier ->
                    SmallHubCard(
                        title = stringResource(R.string.lab_audio_quality),
                        status = qualityName(quality, firstProvider),
                        onClick = { navController.navigate("audio_quality") },
                        modifier = modifier,
                    ) { QualitySketch(quality, firstProvider) }
                }
                val transition: @Composable (Modifier) -> Unit = { modifier ->
                    SmallHubCard(
                        title = stringResource(R.string.lab_transition),
                        status = when (mode) {
                            CrossmixMode.OFF -> stringResource(R.string.lab_transition_off)
                            CrossmixMode.AUTO_CROSSFADE -> stringResource(R.string.lab_transition_auto)
                            CrossmixMode.MANUAL_CROSSFADE -> stringResource(R.string.lab_transition_manual)
                            CrossmixMode.CROSSMIX -> stringResource(R.string.lab_transition_crossmix)
                        },
                        onClick = { navController.navigate("crossmix_settings") },
                        modifier = modifier,
                    ) { TransitionSketch(active = mode != CrossmixMode.OFF) }
                }

                val outputs = LocalPlayerConnection.current?.service?.audioOutputs
                val devices by remember(outputs) { outputs?.devices ?: kotlinx.coroutines.flow.MutableStateFlow(emptyList()) }.collectAsState()
                val usbDac = devices.firstOrNull { it.kind == AudioOutputs.Kind.USB }
                val pass: @Composable (Modifier) -> Unit = { modifier ->
                    SmallHubCard(
                        title = stringResource(R.string.audiopass_hub_title),
                        status = when {
                            usbDac != null -> usbDac.name.ifBlank { stringResource(R.string.audiopass_kind_usb) }
                            devices.any { it.isActive && it.kind == AudioOutputs.Kind.BLUETOOTH } -> stringResource(R.string.audiopass_status_bluetooth)
                            else -> stringResource(R.string.audiopass_status_none)
                        },
                        onClick = { navController.navigate("audio_pass") },
                        modifier = modifier,
                    ) { PassSketch(plugged = usbDac != null) }
                }

                Row(
                    modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)
                        .clip(RoundedCornerShape(19.dp)).background(OpusPanel),
                ) {
                    equalizer(Modifier.weight(1f).fillMaxHeight())
                    Box(Modifier.fillMaxHeight().padding(vertical = 12.dp).width(1.dp).background(OpusDivider))
                    effect(Modifier.weight(1f).fillMaxHeight())
                }
                Text(
                    text = stringResource(R.string.opus_audio_output_heading),
                    color = OpusSecondaryForeground,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(start = 3.dp, top = 16.dp, bottom = 8.dp),
                )
                HorizontalDivider(color = OpusDivider)
                qualityCard(Modifier)
                HorizontalDivider(color = OpusDivider)
                transition(Modifier)
                HorizontalDivider(color = OpusDivider)
                pass(Modifier)
                HorizontalDivider(color = OpusDivider)
            }
        }
    }
}

/** the effects status line, first names then "and 2 more" as in the mock */
@Composable
private fun effectsStatus(effects: List<ActiveEffect>): String {
    val names = effects.map { stringResource(effectLabelRes(it.key)).uppercase() }
    return when {
        names.isEmpty() -> stringResource(R.string.lab_status_all_off)
        names.size <= 2 -> names.joinToString(", ")
        else -> stringResource(R.string.lab_effects_and_more, names.take(2).joinToString(", "), names.size - 2)
    }
}

@Composable
private fun equalizerStatus(eq: EqSettings, userPresets: Map<String, String>): String {
    if (!eq.enabled) return stringResource(R.string.lab_status_off)
    val custom = stringResource(R.string.lab_status_custom)
    val curve = eq.presetId?.let { id -> EqPresets.BuiltIn.firstOrNull { it.id == id }?.name ?: userPresets[id] } ?: custom
    val correction = eq.correction?.takeIf { eq.correctionEnabled }?.model
    return (if (correction != null) "$curve · $correction" else curve).uppercase()
}

@Composable
private fun qualityName(q: AudioQuality, firstProvider: String?): String = when (firstProvider) {
    com.mochyy.mochymusic.module.monochrome.MonochromeModule.Id -> stringResource(R.string.lab_quality_monochrome)
    com.mochyy.mochymusic.module.applemusic.AppleMusicModule.Id -> stringResource(R.string.lab_quality_apple_music)
    else -> stringResource(
        R.string.lab_quality_youtube,
        stringResource(
            when (q) {
                AudioQuality.LOW -> R.string.lab_quality_low
                AudioQuality.MEDIUM -> R.string.lab_quality_medium
                AudioQuality.HIGH -> R.string.lab_quality_high
                else -> R.string.lab_quality_auto
            },
        ),
    )
}

/** the equalizer's and effects' card, a green dot and the state in small type with the name under it */
@Composable
private fun BigHubCard(
    title: String,
    status: String,
    on: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    sketch: @Composable BoxScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .pressBounce(interaction, pressedScale = 0.98f)
            .clickable(interaction, null, onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(Modifier.fillMaxWidth().height(65.dp).damageBoundary(), content = sketch)
        Text(title, color = OpusForeground, fontWeight = FontWeight.Bold, fontSize = 18.sp, minLines = 2)
        StatusLine(status, on)
    }
}

@Composable
private fun SmallHubCard(
    title: String,
    status: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    sketch: @Composable BoxScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = modifier.fillMaxWidth().heightIn(min = 62.dp)
            .pressBounce(interaction, pressedScale = 0.99f)
            .clickable(interaction, null, onClick = onClick)
            .padding(horizontal = 3.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, color = OpusForeground, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
            Text(status.uppercase(), color = OpusSecondaryForeground, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
        }
        Box(Modifier.width(92.dp).height(38.dp).damageBoundary(), content = sketch)
        Icon(
            painter = painterResource(R.drawable.podium_chevron_right),
            contentDescription = null,
            tint = OpusSecondaryForeground,
            modifier = Modifier.size(15.dp),
        )
    }
}

@Composable
private fun StatusLine(status: String, on: Boolean, modifier: Modifier = Modifier) {
    val dot by androidx.compose.animation.animateColorAsState(
        if (on) opusColor(Color(0xFF8BE07A), Color(0xFF35702B)) else OpusSecondaryForeground,
        tween(300), label = "dot",
    )
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(dot))
        Spacer(Modifier.width(8.dp))
        Text(
            status,
            fontFamily = FontFamily.Monospace, fontSize = 10.sp, color = OpusSecondaryForeground,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

/** the sketch's own clock: still unless it's on screen and something should move */
@Composable
private fun sketchTime(moving: () -> Boolean = { true }): androidx.compose.runtime.State<Float> {
    val onScreen = rememberOnScreen()
    val held = rememberPicturesHeld(onScreen)
    return rememberLabTime(held, moving)
}

/** three sliders on a tilted panel, set to your curve's lows, mids and highs */
@Composable
private fun BoxScope.EqualizerSketch(eq: EqSettings) {
    fun band(from: Double, to: Double): Float {
        if (!eq.enabled) return 0f
        val inBand = eq.nodes.filter { it.enabled && it.frequency >= from && it.frequency < to }
        return if (inBand.isEmpty()) 0f else (inBand.sumOf { it.gain } / inBand.size).toFloat()
    }
    val low by animateFloatAsState(band(0.0, 250.0), spring(dampingRatio = 0.6f, stiffness = 140f), label = "low")
    val mid by animateFloatAsState(band(250.0, 4000.0), spring(dampingRatio = 0.6f, stiffness = 140f), label = "mid")
    val high by animateFloatAsState(band(4000.0, 30_000.0), spring(dampingRatio = 0.6f, stiffness = 140f), label = "high")
    val level = remember { LevelFollower() }
    val time = sketchTime { eq.enabled && com.mochyy.mochymusic.eq.audio.AudioTap.isLive }
    val last = remember { floatArrayOf(-1f) }
    val stroke = Sketch
    val fill = OpusPanel
    Canvas(Modifier.fillMaxSize()) {
        val t = time.value
        if (t != last[0]) {
            level.update(0.016f)
            last[0] = t
        }
        val step = size.width.coerceAtMost(size.height * 1.65f) * 0.29f
        val top = 4.dp.toPx()
        val bottom = size.height - top
        val radius = 7.dp.toPx()
        for (index in 0..2) {
            val gain = when (index) {
                0 -> low
                1 -> mid
                else -> high
            }
            val x = center.x + (index - 1) * step
            val resting = when (index) {
                0 -> 0.55f
                1 -> 0.30f
                else -> 0.67f
            }
            val fraction = (resting - gain / 25f + level.punch * 0.04f * sin(t * 9f + index * 2f)).coerceIn(0.15f, 0.85f)
            val y = top + (bottom - top) * fraction
            drawLine(stroke, Offset(x, top), Offset(x, bottom), 2.dp.toPx(), StrokeCap.Round)
            drawCircle(fill, radius, Offset(x, y))
            drawCircle(stroke, radius, Offset(x, y), style = Stroke(2.dp.toPx()))
        }
    }
}

/** big outlined FX letters off the edge; a light runs through them while an effect is on */
@Composable
private fun BoxScope.FxSketch(active: Boolean) {
    val measurer = rememberTextMeasurer()
    val glow by animateFloatAsState(if (active) 1f else 0f, tween(500), label = "fx")
    val time = sketchTime { active }
    val sketch = Sketch
    val shimmer = OpusForeground
    Canvas(Modifier.fillMaxSize()) {
        val style = TextStyle(
            fontFamily = InterFontFamily, fontWeight = FontWeight.Bold,
            fontSize = (size.height / density * 0.72f).sp,
            drawStyle = Stroke(width = 1.6.dp.toPx()),
        )
        val layout = measurer.measure("FX", style)
        val topLeft = Offset((size.width - layout.size.width) / 2f, (size.height - layout.size.height) / 2f)
        drawText(layout, color = sketch, topLeft = topLeft)
        if (glow > 0.01f) {
            val sweep = (time.value * 0.35f) % 1f
            val x = topLeft.x + layout.size.width * (sweep * 1.6f - 0.3f)
            drawText(
                layout,
                brush = Brush.horizontalGradient(
                    listOf(Color.Transparent, shimmer.copy(alpha = 0.85f * glow), Color.Transparent),
                    startX = x - 60.dp.toPx(), endX = x + 60.dp.toPx(),
                ),
                topLeft = topLeft,
            )
        }
    }
}

/** a little waveform, as coarse as what's streaming */
@Composable
private fun BoxScope.QualitySketch(quality: AudioQuality, firstProvider: String?) {
    val fine = when {
        firstProvider == com.mochyy.mochymusic.module.monochrome.MonochromeModule.Id -> 1f
        firstProvider == com.mochyy.mochymusic.module.applemusic.AppleMusicModule.Id -> 0.65f
        quality == AudioQuality.LOW -> 0f
        quality == AudioQuality.MEDIUM -> 0.35f
        else -> 0.65f
    }
    val resolution by animateFloatAsState(fine, tween(600), label = "res")
    val sketch = Sketch
    Canvas(Modifier.fillMaxHeight().width(80.dp).align(Alignment.CenterEnd).padding(end = 6.dp)) {
        val step = (5f - 3.6f * resolution).dp.toPx()
        val levels = (3 + 12 * resolution).roundToInt()
        var x = 0f
        while (x < size.width) {
            val p = x / size.width
            val a = (0.35f + 0.35f * sin(p * 23f) + 0.3f * sin(p * 57f + 1f)).coerceIn(0f, 1f) * (1f - p * 0.6f)
            val q = (a * levels).roundToInt() / levels.toFloat()
            val half = q * size.height * 0.32f
            drawLine(sketch, Offset(x, size.height / 2 - half), Offset(x, size.height / 2 + half), (step * 0.55f).coerceAtLeast(1.dp.toPx()))
            x += step
        }
    }
}

/** a usb-c plug on its cable, brighter while a dac is plugged in */
@Composable
private fun BoxScope.PassSketch(plugged: Boolean) {
    val on by animateFloatAsState(if (plugged) 1f else 0.4f, tween(400), label = "plug")
    val sketch = Sketch
    Canvas(Modifier.fillMaxHeight().width(56.dp).align(Alignment.CenterEnd).padding(end = 7.dp, top = 5.dp, bottom = 5.dp)) {
        val mid = size.height / 2f
        val color = sketch.copy(alpha = on)
        val head = Size(size.width * 0.18f, size.height * 0.36f)
        drawRoundRect(color, Offset(0f, mid - head.height / 2f), head, CornerRadius(1.5.dp.toPx()), style = Stroke(1.6.dp.toPx()))
        val body = Size(size.width * 0.42f, size.height * 0.62f)
        drawRoundRect(color, Offset(head.width, mid - body.height / 2f), body, CornerRadius(4.dp.toPx()), style = Stroke(2.dp.toPx()))
        drawLine(color, Offset(head.width + body.width, mid), Offset(size.width, mid), 2.dp.toPx(), StrokeCap.Round)
    }
}

/** two songs' volumes crossing */
@Composable
private fun BoxScope.TransitionSketch(active: Boolean) {
    val on by animateFloatAsState(if (active) 1f else 0.4f, tween(400), label = "t")
    val sketch = Sketch
    Canvas(Modifier.fillMaxHeight().width(48.dp).align(Alignment.CenterEnd).padding(end = 7.dp, top = 6.dp, bottom = 6.dp)) {
        val w = size.width
        val h = size.height
        val out = Path().apply { moveTo(0f, 0f); cubicTo(w * 0.5f, 0f, w * 0.5f, h, w, h) }
        val inn = Path().apply { moveTo(0f, h); cubicTo(w * 0.5f, h, w * 0.5f, 0f, w, 0f) }
        drawPath(out, sketch.copy(alpha = on), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
        drawPath(inn, sketch.copy(alpha = on), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
    }
}
