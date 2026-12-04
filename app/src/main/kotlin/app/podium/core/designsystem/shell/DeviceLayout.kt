package app.podium.core.designsystem.shell

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import app.podium.core.designsystem.theme.PodiumMotion
import app.podium.core.designsystem.theme.PodiumTheme
import app.podium.core.designsystem.theme.Spacing
import app.podium.core.designsystem.component.KeyboardPanelMinHeight

/** One physical layout: changing pages retargets its dimensions without replacing the screen or Wheel. */
@Composable
fun DeviceLayout(
    modifier: Modifier = Modifier,
    screen: @Composable BoxScope.() -> Unit,
    wheel: @Composable (diameter: Dp) -> Unit,
    powerButton: @Composable () -> Unit,
    connectivityButton: @Composable () -> Unit = {},
    indicators: @Composable () -> Unit = {},
    keyboardOpen: Boolean = false,
    immersive: Boolean = false,
    compact: Boolean = false,
    outputSelector: (@Composable () -> Unit)? = null,
    outputSelectorVisible: Boolean = true,
    volumeControl: (@Composable () -> Unit)? = null,
    hardwarePalette: ShellPalette? = null,
    volumeVisible: Boolean = false,
    volumePosition: VolumeControlPosition = VolumeControlPosition.ABOVE_WHEEL,
    surface: ShellSurface? = null,
) {
    val motion = PodiumTheme.motion
    val page by animateFloatAsState(
        0f,
        tween(if (motion.reduced) 0 else PodiumMotion.SpatialMillis, easing = PodiumMotion.Spatial),
        label = "deviceProportions",
    )
    val volume by animateFloatAsState(
        if (volumeVisible && volumeControl != null) 1f else 0f,
        tween(if (motion.reduced) 0 else 220, easing = PodiumMotion.Standard),
        label = "deviceVolume",
    )
    val outputVisibility by animateFloatAsState(
        0f,
        tween(if (motion.reduced) 0 else PodiumMotion.SpatialMillis, easing = PodiumMotion.Spatial),
        label = "deviceOutput",
    )
    val insets = if (immersive) WindowInsets.displayCutout else WindowInsets.systemBars.union(WindowInsets.displayCutout)
    BoxWithConstraints(modifier.windowInsetsPadding(insets)) {
        val menuDiameter = (maxWidth * 0.58f).coerceIn(216.dp, 300.dp).coerceAtMost(maxHeight * 0.31f)
        val playerDiameter = (maxWidth * 0.62f).coerceIn(216.dp, 300.dp).coerceAtMost(maxHeight * 0.31f)
        val diameter = lerp(menuDiameter, playerDiameter, page)
        val keyboardExtra by animateDpAsState(
            if (keyboardOpen) (KeyboardPanelMinHeight - diameter).coerceAtLeast(0.dp) else 0.dp,
            tween(if (motion.reduced) 160 else PodiumMotion.SpatialMillis, easing = PodiumMotion.Spatial),
            label = "keyboardSpace",
        )
        val wheelHeight = diameter + keyboardExtra
        val width = (maxWidth - Spacing.m * 2).coerceAtLeast(1.dp)
        // JOSI WAV (40 dp), the independent footer (40), outer margins (8). Hidden controls use no space.
        val base = 88.dp + 52.dp * volume
        val menu = fitProportion(width, (maxHeight - menuDiameter - keyboardExtra - base).coerceAtLeast(1.dp), 0.60f, 0.82f)
        val output = if (outputSelector != null) 48.dp else 0.dp
        val playerHeight = minOf(width / 0.95f, (maxHeight - playerDiameter - base - output).coerceAtLeast(1.dp))
        // The menu gains exactly the selector's space above the display. Its lower edge and
        // everything below it stay anchored while the selector collapses or returns.
        val compactHeight = playerHeight + output * (1f - outputVisibility)
        PersonalDeviceLayout(
            width = lerp(menu.first, width, page),
            height = lerp(menu.second, compactHeight, page),
            diameter = diameter,
            wheelHeight = wheelHeight,
            windowHeight = maxHeight,
            screen = screen, wheel = wheel, power = powerButton, connectivity = connectivityButton, indicators = indicators,
            output = outputSelector, volume = volumeControl,
            outputReveal = if (outputSelector != null) outputVisibility * page else 0f,
            volumeReveal = volume,
            volumePosition = volumePosition, surface = surface,
            accessoriesVisible = !keyboardOpen,
            palette = hardwarePalette ?: DeviceAppearance().palette(PodiumTheme.colors.isDark),
        )
    }
}

/** The largest width × height inside [maxW] × [maxH] whose width:height lies in [min]..[max]. */
internal fun fitProportion(maxW: Dp, maxH: Dp, min: Float, max: Float): Pair<Dp, Dp> {
    val ratio = maxW / maxH
    return when {
        ratio > max -> (maxH * max) to maxH
        ratio < min -> maxW to (maxW / min)
        else -> maxW to maxH
    }
}
