// Theme.kt

package com.mochyy.mochymusic.ui.theme

import android.graphics.Bitmap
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.palette.graphics.Palette
import com.materialkolor.score.Score

val DefaultThemeColor = Color(0xFF8E8E8E)

internal val LocalOpusDarkTheme = compositionLocalOf { true }

private val OpusInk = Color(0xFF0B0F1A)
private val OpusBlue = Color(0xFF2563FF)
private val OpusActionBlue = Color(0xFF1C4DCE)

internal val DarkOpusScheme = darkColorScheme(
    primary = Color(0xFFE0E0E0),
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
    primary = OpusActionBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE4EBFF),
    onPrimaryContainer = Color(0xFF102C83),
    secondary = Color(0xFF475569),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE6EBF3),
    onSecondaryContainer = OpusInk,
    tertiary = OpusBlue,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD8F5FF),
    onTertiaryContainer = Color(0xFF003748),
    background = Color.White,
    onBackground = OpusInk,
    surface = Color.White,
    onSurface = OpusInk,
    surfaceVariant = Color(0xFFEDF1F6),
    onSurfaceVariant = Color(0xFF475366),
    surfaceDim = Color(0xFFDBE0E8),
    surfaceBright = Color.White,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF6F8FB),
    surfaceContainer = Color(0xFFEFF2F7),
    surfaceContainerHigh = Color(0xFFE7ECF3),
    surfaceContainerHighest = Color(0xFFDFE5EF),
    outline = Color(0xFF68758A),
    outlineVariant = Color(0xFFCDD5E1),
    inverseSurface = Color(0xFF252A35),
    inverseOnSurface = Color(0xFFF0F3F8),
    inversePrimary = Color(0xFFAEC5FF),
    surfaceTint = OpusBlue,
    error = Color(0xFFB3261E),
    onError = Color.White,
    errorContainer = Color(0xFFFCE8E6),
    onErrorContainer = Color(0xFF601410),
)

@Composable
@ReadOnlyComposable
internal fun opusColor(dark: Color, light: Color): Color =
    if (LocalOpusDarkTheme.current) dark else light

internal val OpusForeground: Color
    @Composable @ReadOnlyComposable get() = opusColor(Color.White, OpusInk)

internal val OpusBackground: Color
    @Composable @ReadOnlyComposable get() = opusColor(Color.Black, Color.White)

internal val OpusSecondaryForeground: Color
    @Composable @ReadOnlyComposable get() = opusColor(Color(0xFFAAAAAE), MaterialTheme.colorScheme.onSurfaceVariant)

internal val OpusPage: Color
    @Composable @ReadOnlyComposable get() = opusColor(Color.Black, Color(0xFFF6F6F7))

internal val OpusPanel: Color
    @Composable @ReadOnlyComposable get() = opusColor(Color(0xFF1B1B1D), Color(0xFFEDEDEF))

internal val OpusDivider: Color
    @Composable @ReadOnlyComposable get() = opusColor(Color(0xFF37373B), Color(0xFFD5D6DA))

/** Keep the artwork hue while leaving room for dark text and controls over light surfaces. */
internal fun lightArtworkTint(artwork: Color, surface: Color): Color =
    artwork.copy(alpha = 0.18f).compositeOver(surface)

@Composable
fun MochyTheme(
    darkTheme: Boolean = true,
    pureBlack: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = remember(pureBlack, darkTheme) {
        if (darkTheme) DarkOpusScheme.pureBlack(pureBlack) else LightOpusScheme
    }

    val resolvedFonts = AppFonts.resolvedFonts()
    val typography = remember(resolvedFonts) { appTypography(resolvedFonts) }
    MaterialTheme(
        colorScheme = colorScheme,
        typography = typography,
    ) {
        CompositionLocalProvider(
            LocalOpusDarkTheme provides darkTheme,
            LocalContentColor provides colorScheme.onSurface,
        ) {
            ProvideTextStyle(value = typography.bodyLarge, content = content)
        }
    }
}

fun Bitmap.extractThemeColor(): Color {
    val colorsToPopulation = Palette.from(this)
        .maximumColorCount(8)
        .generate()
        .swatches
        .associate { it.rgb to it.population }
    val rankedColors = Score.score(colorsToPopulation)
    return Color(rankedColors.first())
}

fun Bitmap.extractGradientColors(): List<Color> {
    val extractedColors = Palette.from(this)
        .maximumColorCount(64)
        .generate()
        .swatches
        .associate { it.rgb to it.population }

    val orderedColors = Score.score(extractedColors, 2, 0xff4285f4.toInt(), true)
        .sortedByDescending { Color(it).luminance() }

    return if (orderedColors.size >= 2)
        listOf(Color(orderedColors[0]), Color(orderedColors[1]))
    else
        listOf(Color(0xFF595959), Color(0xFF0D0D0D))
}

fun ColorScheme.pureBlack(apply: Boolean) =
    if (apply) copy(
        surface = Color.Black,
        background = Color.Black
    ) else this

val ColorSaver = object : Saver<Color, Int> {
    override fun restore(value: Int): Color = Color(value)
    override fun SaverScope.save(value: Color): Int = value.toArgb()
}
