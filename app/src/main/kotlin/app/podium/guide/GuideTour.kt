package app.podium.guide

import app.podium.core.designsystem.i18n.LocalAppLanguage
import app.podium.core.designsystem.i18n.uiText

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.semantics.Role
import app.podium.core.designsystem.i18n.AppLanguage
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.podium.core.designsystem.shell.ShellPalette
import app.podium.core.designsystem.theme.CarbonColors
import app.podium.core.designsystem.theme.PodiumTheme
import app.podium.core.designsystem.theme.Spacing
import app.podium.core.designsystem.type.PodiumText
import app.podium.space.PanelButton
import app.podium.space.SmallKey
import app.podium.space.SpaceType
import kotlinx.coroutines.isActive

/**
 * The tour (D-57), its own screen over everything: a model of the Podium on a dark stage, the
 * camera closing in on the part each checkpoint is about, a finger showing how, and the words
 * beneath. The real Podium isn't used to demonstrate anything; the model can be tried by hand.
 */
internal val LocalGuideVisible = staticCompositionLocalOf { false }

@Composable
internal fun GuideTour(guide: GuideState, palette: ShellPalette) {
    val step = guide.step
    val shown = remember { mutableStateOf<GuideStep?>(null) }
    if (step != null) shown.value = step
    val reduced = PodiumTheme.motion.reduced
    AnimatedVisibility(visible = step != null, enter = fadeIn(tween(if (reduced) 0 else 320)), exit = fadeOut(tween(if (reduced) 0 else 260))) {
        shown.value?.let { TourScreen(it, guide, palette) }
    }
}

@Composable
private fun TourScreen(step: GuideStep, guide: GuideState, palette: ShellPalette) = SpaceType {
    val ink = CarbonColors
    val passed = step in guide.passed
    val reduced = PodiumTheme.motion.reduced
    BackHandler(onBack = guide::back)
    if (step == GuideStep.LANGUAGE) {
        LanguageIntro(guide)
        return@SpaceType
    }
    val title = uiText("Tutorial")
    Box(
        Modifier
            .fillMaxSize()
            .background(TourBackground)
            .semantics { paneTitle = title }
            .pointerInput(Unit) { detectTapGestures { } }, // nothing beneath is operated
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.systemBars)
                .padding(horizontal = Spacing.l, vertical = Spacing.m),
        ) {
            Row(Modifier.fillMaxWidth().height(40.dp), verticalAlignment = Alignment.CenterVertically) {
                if (step.isCheckpoint) {
                    Checkpoints(step, guide.passed, Modifier.weight(1f))
                    Spacer(Modifier.width(Spacing.m))
                    SmallKey("Skip", guide::skip)
                }
            }
            var alternateAction by remember(step) { mutableStateOf<(() -> Unit)?>(null) }
            ModelStage(
                step, palette, onPass = { guide.pass(step) },
                modifier = Modifier.weight(1f).fillMaxWidth(),
                registerAlternate = { alternateAction = it },
            )
            AnimatedContent(
                targetState = step,
                transitionSpec = {
                    val forward = targetState.ordinal > initialState.ordinal
                    if (reduced) fadeIn(tween(0)) togetherWith fadeOut(tween(0)) else
                    (fadeIn(tween(260, delayMillis = 80)) + slideInHorizontally(tween(320)) { if (forward) it / 8 else -it / 8 }) togetherWith
                        (fadeOut(tween(140)) + slideOutHorizontally(tween(220)) { if (forward) -it / 8 else it / 8 })
                },
                label = "tourWords",
            ) { s ->
                Column(
                    Modifier.fillMaxWidth().heightIn(max = 180.dp).verticalScroll(rememberScrollState())
                        .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                ) {
                    s.counter?.let { PodiumText(uiText(it), PodiumTheme.type.caption, ink.labelTertiary) }
                    PodiumText(uiText(s.title), PodiumTheme.type.title, ink.labelPrimary, fontSize = 26.sp, maxLines = 2)
                    Spacer(Modifier.height(Spacing.xs))
                    PodiumText(uiText(s.line), PodiumTheme.type.rowSecondary, ink.labelSecondary, maxLines = Int.MAX_VALUE)
                }
            }
            if (step.isCheckpoint && alternateAction != null) {
                SmallKey("Try with a button") { alternateAction?.invoke() }
            }
            Box(Modifier.fillMaxWidth().height(32.dp), contentAlignment = Alignment.CenterStart) {
                androidx.compose.animation.AnimatedVisibility(passed, enter = fadeIn(tween(if (reduced) 0 else 200)), exit = fadeOut(tween(if (reduced) 0 else 120))) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CheckMark(ink.labelPrimary)
                        Spacer(Modifier.width(Spacing.s))
                        PodiumText(uiText("You've got it"), PodiumTheme.type.rowSecondary, ink.labelPrimary)
                    }
                }
            }
            if (!step.isCheckpoint) {
                PanelButton("Show me around", guide::begin)
                Spacer(Modifier.height(Spacing.s))
                PanelButton(if (step == GuideStep.OFFER) "Not now" else "Skip", guide::skip, emphasized = false)
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                    PanelButton("Back", guide::back, Modifier.weight(1f), emphasized = false)
                    PanelButton(if (step == GuideStep.entries.last()) "Start using Podium" else "Next", guide::next, Modifier.weight(1.6f))
                }
            }
        }
    }
}

/** Six marks across the top: done ones lit, the current one half lit, the rest dark. */
@Composable
private fun Checkpoints(step: GuideStep, passed: Set<GuideStep>, modifier: Modifier) {
    val language = LocalAppLanguage.current
    val ink = CarbonColors
    Row(
        modifier.semantics { contentDescription = language.text(step.counter.orEmpty()) },
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (station in 1..GuideStep.CHECKPOINTS) {
            val color = when {
                station < step.station || (station == step.station && step in passed) -> ink.labelPrimary
                station == step.station -> ink.labelPrimary.copy(alpha = 0.5f)
                else -> ink.separator
            }
            Box(Modifier.weight(1f).height(4.dp).background(color, RoundedCornerShape(2.dp)))
        }
    }
}

@Composable
private fun CheckMark(color: Color) {
    app.podium.core.designsystem.symbol.Symbol(
        app.podium.core.designsystem.symbol.PodiumSymbol.CheckCircle, color, size = 18.dp,
    )
}

/**
 * The stage: the model, the camera's shot for [step], the looping demonstration, and the
 * listener's own tries ([onPass] when one works). [geometry] maps between the stage and the model.
 */
@Composable
internal fun ModelStage(
    step: GuideStep,
    palette: ShellPalette,
    onPass: () -> Unit,
    modifier: Modifier = Modifier,
    geometry: StageGeometry = remember { StageGeometry() },
    registerAlternate: ((() -> Unit) -> Unit)? = null,
) {
    val reduced = PodiumTheme.motion.reduced
    val modelInk = remember(palette) { ModelInk.of(palette) }
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val typeface = PodiumTheme.type.row
    val language = LocalAppLanguage.current
    val labels = remember(measurer, density, typeface, language) { ModelLabels(measurer, density, typeface, language) }
    var clock by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(reduced) {
        if (reduced) return@LaunchedEffect
        val start = androidx.compose.runtime.withFrameNanos { it }
        while (isActive) androidx.compose.runtime.withFrameNanos { clock = (it - start) / 1e9f }
    }
    var stepStart by remember { mutableFloatStateOf(0f) }
    val user = remember(step) { TourUser(step) }
    val camera = remember { Camera() }
    LaunchedEffect(step) {
        stepStart = clock
        camera.moveTo(Shot.of(step), reduced)
    }
    val pass by rememberUpdatedState(onPass)
    LaunchedEffect(step, registerAlternate != null) {
        if (step.isCheckpoint) registerAlternate?.invoke {
            user.tryAccessible(step, clock)
            pass()
        }
    }
    Canvas(
        modifier
            .clipToBounds()
            .semantics { contentDescription = language.text(step.demo) }
            .pointerInput(step, user) { tourGestures(step, user, geometry, { clock }, { pass() }) },
    ) {
        val now = if (reduced) 0f else clock
        val scene = if (user.active(now)) {
            user.scene(step, now, reduced)
        } else {
            Demo.scene(step, if (reduced) Demo.stillFrame(step) else (now - stepStart).coerceAtLeast(0f) % Demo.period(step))
        }
        geometry.update(this, camera, scene)
        drawStage(geometry, camera, modelInk, labels, scene, now)
    }
}

@Composable
private fun LanguageIntro(guide: GuideState) {
    val current = LocalAppLanguage.current
    var choice by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(current) }
    val ink = CarbonColors
    Column(
        Modifier.fillMaxSize().background(TourBackground)
            .pointerInput(Unit) { detectTapGestures { } }
            .windowInsetsPadding(WindowInsets.systemBars)
            .padding(horizontal = Spacing.l, vertical = Spacing.m),
        verticalArrangement = Arrangement.Center,
    ) {
        PodiumText("Language / Idioma", PodiumTheme.type.title, ink.labelPrimary, fontSize = 26.sp)
        Spacer(Modifier.height(Spacing.l))
        AppLanguage.entries.forEach { language ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .selectable(selected = choice == language, role = Role.RadioButton) { choice = language },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PodiumText(language.nativeName, PodiumTheme.type.row, ink.labelPrimary, Modifier.weight(1f))
                if (choice == language) CheckMark(ink.labelPrimary)
            }
        }
        Spacer(Modifier.height(Spacing.l))
        androidx.compose.runtime.CompositionLocalProvider(LocalAppLanguage provides choice) {
            PanelButton("Continue", { guide.chooseLanguage(choice) })
        }
    }
}

private val TourBackground = Color(0xFF09090B)
