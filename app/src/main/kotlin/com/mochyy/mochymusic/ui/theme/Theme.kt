// Theme.kt

package com.mochyy.mochymusic.ui.theme

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.navigation.NavBackStackEntry
import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.platform.LocalContext
import app.podium.opusArtworkLoader
import app.podium.core.designsystem.artwork.LocalArtworkLoader
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.SaverScope
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb

val DefaultThemeColor = Color(0xFF8E8E8E)

internal val LocalOpusDarkTheme = compositionLocalOf { true }

private val OpusLightPanel = Color(0xFFE8E8E8)
private val OpusInk = Color(0xFF0B0F1A)
internal val OpusAccent = Color(0xFF65B9F2)

internal val OpusAccentForeground: Color
    get() = OpusAccent

internal val DarkOpusScheme = darkColorScheme(
    primary = OpusAccent,
    onPrimary = Color.Black,
    primaryContainer = Color(0xFF333333),
    onPrimaryContainer = Color.White,
    secondary = Color(0xFFB0B0B0),
    onSecondary = Color.Black,
    secondaryContainer = Color(0xFF2C2C2C),
    onSecondaryContainer = Color.White,
    background = Color.Black,
    onBackground = Color.White,
    surface = Color.Black,
    onSurface = Color.White,
    surfaceVariant = Color(0xFF1A1A1A),
    onSurfaceVariant = Color.White,
    surfaceTint = Color.Black
)

internal val LightOpusScheme = lightColorScheme(
    primary = OpusAccent,
    onPrimary = OpusInk,
    primaryContainer = Color(0xFFE4EBFF),
    onPrimaryContainer = Color(0xFF102C83),
    secondary = Color(0xFF475569),
    onSecondary = Color.White,
    secondaryContainer = OpusLightPanel,
    onSecondaryContainer = OpusInk,
    tertiary = OpusAccent,
    onTertiary = OpusInk,
    tertiaryContainer = Color(0xFFD8F5FF),
    onTertiaryContainer = Color(0xFF003748),
    background = Color.White,
    onBackground = OpusInk,
    surface = Color.White,
    onSurface = OpusInk,
    surfaceVariant = OpusLightPanel,
    onSurfaceVariant = Color(0xFF475366),
    surfaceDim = Color(0xFFD8D8D8),
    surfaceBright = Color.White,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF1F1F1),
    surfaceContainer = OpusLightPanel,
    surfaceContainerHigh = Color(0xFFE2E2E2),
    surfaceContainerHighest = Color(0xFFD8D8D8),
    outline = Color(0xFF68758A),
    outlineVariant = Color(0xFFCDD5E1),
    inverseSurface = Color(0xFF252A35),
    inverseOnSurface = Color(0xFFF0F3F8),
    inversePrimary = Color(0xFFAEC5FF),
    surfaceTint = OpusAccent,
    error = Color(0xFFB3261E),
    onError = Color.White,
    errorContainer = Color(0xFFFCE8E6),
    onErrorContainer = Color(0xFF601410),
)

@Composable
@ReadOnlyComposable
internal fun opusColor(dark: Color, light: Color): Color =
    if (LocalOpusDarkTheme.current) dark else light

internal val LocalArtworkForeground = compositionLocalOf<Color?> { null }
internal val LocalDarkArtworkEntries = staticCompositionLocalOf<SnapshotStateMap<String, Unit>?> { null }

/** Keep system glyphs readable on a dark artwork destination, including during tab changes. */
@Composable
internal fun DarkArtworkSystemBars(active: Boolean) {
    if (!active) return
    val entries = LocalDarkArtworkEntries.current ?: return
    val entry = LocalViewModelStoreOwner.current as? NavBackStackEntry ?: return
    DisposableEffect(entries, entry.id) {
        entries[entry.id] = Unit
        onDispose { entries.remove(entry.id) }
    }
}
private val LocalOpusSecondaryInk = compositionLocalOf { Color(0xFFAAAAAE) }

/** Readable foreground chosen from the actual artwork, not the app's theme. */
internal fun transitioningArtworkForeground(backdrop: Color, lightInk: Color = OpusInk): Color {
    val mix = ((backdrop.luminance() - 0.145f) / 0.068f).coerceIn(0f, 1f)
    return lerp(Color.White, lightInk, mix * mix * (3f - 2f * mix))
}

internal fun artworkForeground(color: Color): Color =
    if (color.luminance() > 0.179f) Color.Black else Color.White

internal val OpusForeground: Color
    @Composable @ReadOnlyComposable get() = LocalArtworkForeground.current ?: MaterialTheme.colorScheme.onSurface

internal val OpusBackground: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.background

internal val OpusSecondaryForeground: Color
    @Composable @ReadOnlyComposable get() = LocalArtworkForeground.current?.copy(alpha = 0.78f) ?: LocalOpusSecondaryInk.current

internal val OpusPage: Color
    @Composable @ReadOnlyComposable get() = OpusBackground

internal val OpusPanel: Color
    @Composable @ReadOnlyComposable get() = opusColor(Color(0xFF1B1B1D), OpusLightPanel)

internal val OpusDivider: Color
    @Composable @ReadOnlyComposable get() = opusColor(Color(0xFF37373B), Color(0xFFCDCDCD))

/** Keep the artwork hue while leaving room for dark text and controls over light surfaces. */
internal fun lightArtworkTint(artwork: Color, surface: Color): Color =
    artwork.copy(alpha = 0.18f).compositeOver(surface)

/** Give a dynamic backdrop as much artwork colour as its foreground contrast allows. */
internal fun readableArtworkColor(artwork: Color, surface: Color, foreground: Color, ratio: Float = 4.5f): Color {
    val foregroundLuminance = foreground.luminance() + 0.05f
    fun contrast(color: Color): Float {
        val luminance = color.luminance() + 0.05f
        return maxOf(luminance, foregroundLuminance) / minOf(luminance, foregroundLuminance)
    }
    if (contrast(artwork) >= ratio) return artwork
    var safe = 0f
    var unsafe = 1f
    repeat(9) {
        val weight = (safe + unsafe) / 2f
        if (contrast(lerp(surface, artwork, weight)) >= ratio) safe = weight else unsafe = weight
    }
    return lerp(surface, artwork, safe)
}

/** Artwork hue stays intact; light/dark tonal values are calibrated against the Podium reference. */
internal fun podiumInspiredArtworkTone(artwork: Color, surface: Color, foreground: Color, dark: Boolean): Color {
    val hsl = FloatArray(3)
    androidx.core.graphics.ColorUtils.colorToHSL(artwork.toArgb(), hsl)
    val saturation = (hsl[1] * (if (dark) 0.94f else 0.83f)).coerceIn(0f, 1f)
    val lightness = if (dark) (0.16f + hsl[2] * 0.25f).coerceIn(0.16f, 0.38f)
        else (0.67f + hsl[2] * 0.22f).coerceIn(0.67f, 0.89f)
    val tone = Color(androidx.core.graphics.ColorUtils.HSLToColor(floatArrayOf(hsl[0], saturation, lightness)))
    return readableArtworkColor(tone, surface, foreground)
}

/** The expanded player uses the established dark presentation while its surroundings keep the app theme. */
@Composable
internal fun OpusPlayerTheme(pureBlack: Boolean = false, content: @Composable () -> Unit) {
    val scheme = remember(pureBlack) { DarkOpusScheme.pureBlack(pureBlack) }
    ProvideOpusColors(scheme, darkTheme = true, content = content)
}

@Composable
internal fun ProvideOpusColors(scheme: ColorScheme, darkTheme: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme) {
        CompositionLocalProvider(
            LocalOpusDarkTheme provides darkTheme,
            LocalArtworkForeground provides null,
            LocalContentColor provides scheme.onSurface,
            LocalOpusSecondaryInk provides (if (darkTheme) Color(0xFFAAAAAE) else scheme.onSurfaceVariant),
            content = content,
        )
    }
}

@Composable
fun MochyTheme(
    darkTheme: Boolean = true,
    pureBlack: Boolean = false,
    content: @Composable () -> Unit,
) {
    val target = remember(pureBlack, darkTheme) {
        if (darkTheme) DarkOpusScheme.pureBlack(pureBlack) else LightOpusScheme
    }
    val transition = tween<Color>(180)
    val page = animateColorAsState(target.background, transition, label = "Theme background").value
    val surface = animateColorAsState(target.surface, transition, label = "Theme surface").value
    val secondary = animateColorAsState(
        if (darkTheme) Color(0xFFAAAAAE) else target.onSurfaceVariant,
        transition,
        label = "Theme secondary text",
    ).value
    val ink = transitioningArtworkForeground(surface, LightOpusScheme.onSurface)
    val variantInk = if (darkTheme) target.onSurfaceVariant else secondary
    val colorScheme = remember(target, page, surface, ink, variantInk) {
        target.copy(background = page, surface = surface, onBackground = ink, onSurface = ink, onSurfaceVariant = variantInk)
    }
    val context = LocalContext.current.applicationContext
    val loader = remember(context) { opusArtworkLoader(context) }

    val resolvedFonts = AppFonts.resolvedFonts()
    val typography = remember(resolvedFonts) { appTypography(resolvedFonts) }
    MaterialTheme(
        colorScheme = colorScheme,
        typography = typography,
    ) {
        CompositionLocalProvider(
            LocalOpusDarkTheme provides darkTheme,
            LocalArtworkForeground provides null,
            LocalContentColor provides colorScheme.onSurface,
            LocalArtworkLoader provides loader,
            LocalOpusSecondaryInk provides secondary,
        ) {
            ProvideTextStyle(value = typography.bodyLarge, content = content)
        }
    }
}

fun Bitmap.extractThemeColor(): Color = vintageCoverColors().side


fun ColorScheme.pureBlack(apply: Boolean) =
    if (apply) copy(
        surface = Color.Black,
        background = Color.Black
    ) else this

val ColorSaver = object : Saver<Color, Int> {
    override fun restore(value: Int): Color = Color(value)
    override fun SaverScope.save(value: Color): Int = value.toArgb()
}
