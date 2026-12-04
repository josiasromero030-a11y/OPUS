package app.podium.core.designsystem.shell

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import app.podium.core.designsystem.theme.DisplayTheme
import app.podium.core.designsystem.theme.VirtualDisplay
import app.podium.core.designsystem.theme.oklchToColor
import app.podium.core.designsystem.theme.srgbToOklab
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * The device's finish: [FinishPreset.available] is the curated selector. Legacy values are kept
 * for compatibility with old data and tooling, but never offered or restored as active themes.
 */
enum class FinishPreset(val label: String, internal val baseArgb: Int?) {
    GLASS("Glass", null),
    STEEL_GRAY("Steel gray", 0xFF5A5F66.toInt()),
    BURGUNDY("Burgundy", 0xFF5C1D2B.toInt()),
    GLACIER_BLUE("Glacier blue", 0xFFB4CFDF.toInt()),
    SILVER("Silver", 0xFFD6D8DB.toInt()),
    CUSTOM("Custom color", null),
    SATIN_ALUMINUM("Aluminio satinado", 0xFF949698.toInt()),
    NACRE("Nácar", 0xFFF1E8DB.toInt()),
    ANODIZED_BLUE("Azul anodizado", 0xFF175DCE.toInt()),
    MINT_GREEN("Verde menta", 0xFFADE0C3.toInt()),
    CHERRY_RED("Rojo cereza", 0xFFBD1636.toInt()),
    POLAR_SILVER("Plata polar", 0xFFDCE5EE.toInt());

    companion object {
        /** The only selectable finishes. Legacy constants remain solely to read old data/tools. */
        val available: List<FinishPreset> = listOf(NACRE, ANODIZED_BLUE, MINT_GREEN, CHERRY_RED, POLAR_SILVER, SATIN_ALUMINUM)
        fun restore(name: String?): FinishPreset = available.firstOrNull { it.name == name } ?: POLAR_SILVER
    }
}

@Immutable
data class DeviceAppearance(
    val preset: FinishPreset = FinishPreset.POLAR_SILVER,
    /** Used when [preset] is [FinishPreset.CUSTOM]. Opaque ARGB. */
    val customArgb: Int = DEFAULT_CUSTOM,
    /** Grain strength, 0–1. Solid finishes only. */
    val grain: Float = DEFAULT_GRAIN,
    /** The display's visual system; the six current body finishes remain independent of it. */
    val display: DisplayTheme = DisplayTheme.GLASS,
    /** Flakes in the body's material (D-41). Solid finishes only; off by default. */
    val glitter: Glitter = Glitter(),
    /** The display's font, background and contrast (D-41). Never the body. */
    val screen: VirtualDisplay = VirtualDisplay(),
) {
    val isGlass: Boolean get() = !display.isIndustrial && preset == FinishPreset.GLASS

    /**
     * The solid base colour, or null for Glass. Carbon comes in blackened steel (D-101); Bone and
     * Custom in matte black hardware (D-29).
     */
    val baseArgb: Int? get() = when {
        preset in FinishPreset.available -> preset.baseArgb
        display == DisplayTheme.CARBON -> BLACKENED_STEEL
        display.isIndustrial -> MATTE_BLACK
        preset == FinishPreset.CUSTOM -> customArgb
        else -> preset.baseArgb
    }

    companion object {
        const val DEFAULT_CUSTOM = 0xFF2F6F5E.toInt()
        const val DEFAULT_GRAIN = 0.25f
        const val MATTE_BLACK = 0xFF171717.toInt()

        /** Carbon's hardware (D-101): blackened, brushed steel. */
        const val BLACKENED_STEEL = 0xFF16171A.toInt()
    }
}

/**
 * Colours for one finish, derived in OKLCH so every base colour — including any custom hex — gets
 * a body with a gentle top-to-bottom light falloff and a Wheel that reads as a separate piece.
 */
@Immutable
data class ShellPalette(
    val isGlass: Boolean,
    /** Light bodies take dark legends and dark status-bar icons. */
    val isLight: Boolean,
    val bodyTop: Color,
    val bodyBottom: Color,
    val ring: Color,
    val ringRim: Color,
    val center: Color,
    val legend: Color,
    val pressShade: Color,
    val grain: Float,
    /** Matte industrial hardware: flat surfaces, no sheen, no drop shadows (D-29). */
    val matte: Boolean = false,
    /**
     * Carbon's blackened steel (D-101): a brushed body and a spun-metal Wheel that turns with the
     * finger, with real bevels, seams and contact shadows.
     */
    val metal: Boolean = false,
    /** The body's glitter (off unless chosen) and the two colours its flakes take from the body. */
    val glitter: Glitter = Glitter(),
    val glitterLight: Color = Color.Unspecified,
    val glitterDark: Color = Color.Unspecified,
    val brushedAluminum: Boolean = false,
    /** Body engraving and external controls are independent of the Wheel's legends. */
    val bodyLegend: Color = legend,
    val controlFace: Color = ring,
    val controlInk: Color = legend,
    val controlRim: Color = ringRim,
    val accent: Color = legend,
    val sliderFace: Color = center,
    val horizontalBrush: Boolean = false,
    val pearlescent: Boolean = false,
)

fun DeviceAppearance.palette(darkTheme: Boolean): ShellPalette {
    if (preset == FinishPreset.SATIN_ALUMINUM) return SatinShellPalette.copy(
        grain = grain.coerceIn(0f, 1f), glitter = glitter,
    )
    curatedPalette()?.let { return it }
    val base = baseArgb ?: return ShellPalette(
        isGlass = true,
        isLight = !darkTheme,
        bodyTop = Color.Unspecified,
        bodyBottom = Color.Unspecified,
        ring = Color.Unspecified,
        ringRim = Color.Unspecified,
        center = Color.Unspecified,
        legend = Color.Unspecified,
        pressShade = Color.Black.copy(alpha = if (darkTheme) 0.16f else 0.08f),
        grain = 0f,
    )
    if (display == DisplayTheme.CARBON) {
        // Blackened steel: graphite and near-black, the light neutral (never gold), legends in a warm
        // off-white engraved into the metal.
        return ShellPalette(
            isGlass = false,
            isLight = false,
            bodyTop = Color(0xFF1C1D20),
            bodyBottom = Color(0xFF0D0E10),
            ring = Color(0xFF1E1F22),
            ringRim = Color.White.copy(alpha = 0.09f),
            center = Color(0xFF18191C),
            legend = Color(0xFFDAD7D0),
            pressShade = Color.Black.copy(alpha = 0.22f),
            grain = grain.coerceIn(0f, 1f),
            metal = true,
            glitter = glitter,
            glitterLight = Color(0xFFC9CCD0),
            glitterDark = Color(0xFF000000),
        )
    }
    if (display.isIndustrial) {
        // Matte black instrument hardware: a barely lighter wheel, a hairline rim, off-white legends.
        return ShellPalette(
            isGlass = false,
            isLight = false,
            bodyTop = Color(0xFF1A1A1A),
            bodyBottom = Color(0xFF141414),
            ring = Color(0xFF1F1F1E),
            ringRim = Color.White.copy(alpha = 0.07f),
            center = Color(0xFF181818),
            legend = Color(0xFFCFCBC2),
            pressShade = Color.White.copy(alpha = 0.05f),
            grain = grain.coerceIn(0f, 1f),
            matte = true,
            // Matte black with fine silver flakes, and darker specks that barely show.
            glitter = glitter,
            glitterLight = Color(0xFFC9CCD0),
            glitterDark = Color(0xFF000000),
        )
    }
    val (l, a, b) = srgbToOklab(base)
    val c = hypot(a, b)
    val h = Math.toDegrees(atan2(b, a))
    val light = l > 0.62
    fun lc(dl: Double, cScale: Double = 1.0) = oklchToColor((l + dl).coerceIn(0.05, 0.98), c * cScale, h)
    return ShellPalette(
        isGlass = false,
        isLight = light,
        bodyTop = lc(+0.035),
        bodyBottom = lc(-0.055),
        // Light bodies get a paler wheel (the classic white-wheel look); dark ones a deeper wheel.
        ring = if (light) lc(+0.07, 0.55) else lc(-0.05, 0.9),
        ringRim = if (light) lc(-0.14).copy(alpha = 0.45f) else Color.White.copy(alpha = 0.10f),
        center = lc(0.0),
        legend = if (light) oklchToColor(0.45, c * 0.5, h) else oklchToColor(0.86, c * 0.3, h),
        pressShade = Color.Black.copy(alpha = if (light) 0.08f else 0.18f),
        grain = grain.coerceIn(0f, 1f),
        // Flakes of the body's own colour: lighter, a little less saturated (catching light), and
        // darker (facing away). A light body gets mostly darker specks; a dark one, silvery ones.
        glitter = glitter,
        glitterLight = oklchToColor((l + if (light) 0.16 else 0.34).coerceAtMost(0.98), c * 0.55, h),
        glitterDark = oklchToColor((l - if (light) 0.30 else 0.18).coerceAtLeast(0.04), c * 0.9, h),
    )
}

/** Explicit material pairs: a light case need not imply a light Wheel (notably Polar Silver). */
private fun DeviceAppearance.curatedPalette(): ShellPalette? {
    fun c(value: Long) = Color(value)
    fun finish(light: Boolean, top: Long, bottom: Long, ring: Long, center: Long, rim: Long,
        legend: Long, bodyInk: Long, control: Long, controlInk: Long, accent: Long, slider: Long,
        brushed: Boolean = false, pearl: Boolean = false) = ShellPalette(
        isGlass = false, isLight = light, bodyTop = c(top), bodyBottom = c(bottom),
        ring = c(ring), center = c(center), ringRim = c(rim), legend = c(legend),
        pressShade = Color.Black.copy(alpha = if (light) 0.10f else 0.18f),
        // Fine satin and pearl surfaces keep the user-selected grain deliberately subtle.
        grain = grain.coerceIn(0f, 1f) * 0.35f, glitter = glitter,
        glitterLight = c(top), glitterDark = c(bottom),
        bodyLegend = c(bodyInk), controlFace = c(control), controlInk = c(controlInk),
        controlRim = c(rim), accent = c(accent), sliderFace = c(slider),
        horizontalBrush = brushed, pearlescent = pearl,
    )
    return when (preset) {
        FinishPreset.NACRE -> finish(true, 0xFFF8F2E9, 0xFFDED1C0, 0xFFE8E4DF, 0xFFF1ECE5, 0xFFB4AA9C,
            0xFF363C43, 0xFF484B50, 0xFFD3C8B9, 0xFF343B43, 0xFF3C83B5, 0xFFBEB1A1, pearl = true)
        FinishPreset.ANODIZED_BLUE -> finish(false, 0xFF2776F1, 0xFF0B3A94, 0xFF14233C, 0xFF182D50, 0xFF527AA9,
            0xFFF1F5FA, 0xFFE4EBF6, 0xFF142D57, 0xFFF1F5FA, 0xFF8AC7FF, 0xFF6388B6, brushed = true)
        FinishPreset.MINT_GREEN -> finish(true, 0xFFD0F3DF, 0xFF93C8AE, 0xFF20504D, 0xFF326763, 0xFF598D81,
            0xFFF0F7EE, 0xFF244A43, 0xFF9BBEAB, 0xFF173C37, 0xFF245F58, 0xFF83B79F)
        FinishPreset.CHERRY_RED -> finish(false, 0xFFDB2546, 0xFF871028, 0xFF23262A, 0xFF30373D, 0xFF725C64,
            0xFFF1ECEA, 0xFFFFE3DF, 0xFF68162A, 0xFFFFEDE8, 0xFFFFADB0, 0xFFA9576D, brushed = true)
        FinishPreset.POLAR_SILVER -> finish(true, 0xFFEFF4F8, 0xFFC6D2E0, 0xFF20262E, 0xFF323C47, 0xFF697987,
            0xFFF4F7FB, 0xFF303D49, 0xFFB8C7D6, 0xFF293845, 0xFF337DA6, 0xFF879AAE, brushed = true)
        else -> null
    }
}

/** "#RRGGBB" for an opaque colour. */
fun formatHex(argb: Int): String = "#%06X".format(argb and 0xFFFFFF)

/** Parses "#RRGGBB" or "RRGGBB" (case-insensitive); null if it isn't exactly six hex digits. */
fun parseHex(text: String): Int? {
    val digits = text.trim().removePrefix("#")
    if (digits.length != 6 || !digits.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) return null
    return (0xFF000000.toInt()) or digits.toInt(16)
}

/**
 * Walks a colour's hue in OKLCH. Lightness and chroma come from the starting colour and only the
 * angle accumulates, so a full turn returns to the start instead of drifting (each step's gamut
 * clipping is never fed back into the next).
 */
@Immutable
data class HueWalk(private val l: Double, private val c: Double, private val h: Double) {
    fun turned(degrees: Double): HueWalk = copy(h = h + degrees)

    val argb: Int get() = oklchToColor(l, c, h).toArgb()

    companion object {
        fun of(argb: Int): HueWalk {
            val (l, a, b) = srgbToOklab(argb)
            return HueWalk(l, hypot(a, b), Math.toDegrees(atan2(b, a)))
        }
    }
}
