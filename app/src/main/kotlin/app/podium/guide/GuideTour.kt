package app.podium.guide

import app.podium.core.designsystem.i18n.LocalAppLanguage

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import app.podium.core.designsystem.shell.DeviceAppearance
import app.podium.core.designsystem.shell.ShellPalette
import app.podium.core.designsystem.shell.palette
import app.podium.core.designsystem.theme.PodiumTheme
import kotlinx.coroutines.isActive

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
    staticPreview: Boolean = false,
) {
    val reduced = staticPreview || PodiumTheme.motion.reduced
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
            .then(if (staticPreview) Modifier else Modifier.pointerInput(step, user) {
                tourGestures(step, user, geometry, { clock }, { pass() })
            }),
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
internal fun VintageStudioPreview(modifier: Modifier = Modifier) {
    val palette = remember { DeviceAppearance().palette(darkTheme = true) }
    ModelStage(
        GuideStep.WELCOME,
        palette,
        onPass = {},
        modifier = modifier.background(TourBackground),
        staticPreview = true,
    )
}

private val TourBackground = Color(0xFF09090B)
