package app.podium.feature.settings

import app.podium.core.designsystem.i18n.LocalAppLanguage
import app.podium.core.designsystem.i18n.uiText
import app.podium.core.designsystem.shell.VolumeControlDesign
import app.podium.core.designsystem.shell.VolumeControlPosition

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.podium.core.designsystem.component.FocusList
import app.podium.core.designsystem.component.ListInputEffect
import app.podium.core.designsystem.component.LocalMiniature
import app.podium.core.designsystem.component.LocalScreenInsets
import app.podium.core.designsystem.component.MenuPreview
import app.podium.core.designsystem.component.MenuRow
import app.podium.core.designsystem.component.MessageState
import app.podium.core.designsystem.component.ProgressBar
import app.podium.core.designsystem.shell.palette
import app.podium.core.designsystem.shell.DeviceAppearance
import app.podium.core.designsystem.symbol.PodiumSymbol
import app.podium.core.designsystem.theme.DisplayTheme
import app.podium.core.designsystem.theme.DisplayBackground
import app.podium.core.designsystem.theme.LocalPodiumType
import app.podium.core.designsystem.theme.LyricsTheme
import app.podium.core.designsystem.theme.PodiumTheme
import app.podium.core.designsystem.theme.Spacing
import app.podium.core.designsystem.theme.TextContrast
import app.podium.core.designsystem.type.DisplayFont
import app.podium.core.designsystem.type.LyricsFont
import app.podium.core.designsystem.type.LyricsTypeface
import app.podium.core.designsystem.type.LocalTypographyPreset
import app.podium.core.designsystem.type.PodiumText
import app.podium.core.designsystem.type.TypographyPreset
import app.podium.core.interaction.FocusListState
import app.podium.core.interaction.InputTargetEffect
import app.podium.core.interaction.PodiumInput
import app.podium.core.interaction.WheelButton
import app.podium.core.interaction.WheelContext
import app.podium.core.interaction.rememberFocusListState
import app.podium.core.interaction.rememberPodiumHaptics
import kotlin.math.roundToInt

/*
 * Settings ▸ Appearance (D-41, PODIUM_CUSTOMIZATION.md §8): the device body (finish, grain, glitter)
 * and the virtual display (theme, font, background, contrast), each one more Podium menu. Choices
 * are tried on the device itself as the Wheel turns; Center keeps them, Menu puts the old look back.
 */

/** A 0–1 level in Appearance, edited with the Wheel and previewed live ([LevelScreen]). */
enum class AppearanceLevel(val label: String, val step: Float) {
    Grain("Grain", 0.04f),
    GlitterAmount("Glitter amount", 0.05f),
    GlitterGlow("Glitter glow", 0.05f),
    GlitterDensity("Glitter density", 0.05f),
    GlitterSize("Glitter size", 0.05f),
    GlitterOpacity("Glitter opacity", 0.05f),
    BackgroundOpacity("Background opacity", 0.05f),
    ;

    fun read(a: DeviceAppearance): Float = when (this) {
        Grain -> a.grain
        GlitterAmount -> a.glitter.amount
        GlitterGlow -> a.glitter.glow
        GlitterDensity -> a.glitter.density
        GlitterSize -> a.glitter.size
        GlitterOpacity -> a.glitter.opacity
        BackgroundOpacity -> a.screen.imageOpacity
    }

    fun write(a: DeviceAppearance, value: Float): DeviceAppearance {
        val v = value.coerceIn(0f, 1f)
        return when (this) {
            Grain -> a.copy(grain = v)
            GlitterAmount -> a.copy(glitter = a.glitter.copy(amount = v))
            GlitterGlow -> a.copy(glitter = a.glitter.copy(glow = v))
            GlitterDensity -> a.copy(glitter = a.glitter.copy(density = v))
            GlitterSize -> a.copy(glitter = a.glitter.copy(size = v))
            GlitterOpacity -> a.copy(glitter = a.glitter.copy(opacity = v))
            BackgroundOpacity -> a.copy(screen = a.screen.copy(imageOpacity = v))
        }
    }

    /** Why this level can't be adjusted right now (title, next step), or null when it can. */
    fun unavailable(a: DeviceAppearance): Pair<String, String>? = when (this) {
        Grain -> if (a.isGlass) "Grain needs a solid finish" to "Choose a finish other than Glass, then come back here." else null
        GlitterAmount, GlitterGlow, GlitterDensity, GlitterSize, GlitterOpacity -> when {
            a.isGlass -> "Glitter needs a solid finish" to "Choose a finish other than Glass, then come back here."
            !a.glitter.enabled -> "Glitter is off" to "Turn Glitter on in Device body, then come back here."
            else -> null
        }
        BackgroundOpacity -> if (a.screen.backgroundFor(a.display) != DisplayBackground.IMAGE) {
            "No background picture" to "Choose Image under Background first."
        } else null
    }
}

/** Whether the chosen background picture can be shown (the app reads it). */
enum class BackgroundImageStatus { NONE, READY, UNAVAILABLE }

private enum class AppearanceRow { Finish, DeviceBody, VirtualDisplay, NowPlaying, Lyrics, Stickers, Transparency, VolumeControl, ResetTheme }

/** Settings ▸ Appearance: the body, and the display inside it. */
@Composable
fun AppearanceScreen(repository: DeviceSettingsRepository, onDeviceBody: () -> Unit, onVirtualDisplay: () -> Unit, onVolumeControl: () -> Unit = {}, onFinish: () -> Unit = {}, onLyrics: () -> Unit = {}, onPlayback: () -> Unit = {}, onStickers: (() -> Unit)? = null, focusPlayback: Boolean = false) {
    val appearance by repository.appearance.collectAsStateWithLifecycle()
    val shell = !app.podium.core.designsystem.component.LocalModernInterface.current
    val opaque by repository.shellReduceTransparency.collectAsStateWithLifecycle()
    val canReduceTransparency = app.podium.core.designsystem.glass.LocalGlassTier.current != app.podium.core.designsystem.glass.GlassTier.Solid
    val rows = AppearanceRow.entries.filter {
        if (shell) it != AppearanceRow.VolumeControl && (it != AppearanceRow.Transparency || canReduceTransparency) &&
            (it != AppearanceRow.Stickers || onStickers != null)
        else it !in listOf(AppearanceRow.Transparency, AppearanceRow.NowPlaying, AppearanceRow.Lyrics, AppearanceRow.Stickers)
    }
    val focus = rememberFocusListState("appearance")
    if (focusPlayback) {
        val playback = rows.indexOf(AppearanceRow.NowPlaying)
        LaunchedEffect(focus, playback) { focus.focus(playback) }
    }
    val canvas = PodiumTheme.colors.canvas
    val finishColor = appearance.palette(PodiumTheme.colors.isDark).bodyTop
    val activate: (Int) -> Unit = { index ->
        when (rows[index]) {
            AppearanceRow.Transparency -> repository.setShellReduceTransparency(!opaque)
            AppearanceRow.NowPlaying -> onPlayback()
            AppearanceRow.Lyrics -> onLyrics()
            AppearanceRow.Stickers -> onStickers?.invoke()
            AppearanceRow.Finish -> onFinish()
            AppearanceRow.ResetTheme -> repository.resetFinish()
            AppearanceRow.DeviceBody -> onDeviceBody()
            AppearanceRow.VirtualDisplay -> onVirtualDisplay()
            AppearanceRow.VolumeControl -> onVolumeControl()
        }
    }
    ListInputEffect(focus, onActivate = activate)
    FocusList(
        items = rows,
        state = focus,
        key = { it },
        contentPadding = LocalScreenInsets.current.listPadding(),
        onActivate = activate,
        preview = { row ->
            when (row) {
                AppearanceRow.Finish, AppearanceRow.ResetTheme -> MenuPreview.Swatch(finishColor)
                AppearanceRow.DeviceBody -> appearance.baseArgb?.let { MenuPreview.Swatch(Color(it)) } ?: MenuPreview.Instrument
                AppearanceRow.VirtualDisplay -> MenuPreview.Swatch(canvas)
                AppearanceRow.Transparency, AppearanceRow.NowPlaying, AppearanceRow.Lyrics, AppearanceRow.Stickers, AppearanceRow.VolumeControl -> MenuPreview.Instrument
            }
        },
        modifier = Modifier.fillMaxSize(),
    ) { row, _, focused ->
        when (row) {
            // The glimpse beyond the arc shows each half; the paper column is too narrow for summaries.
            AppearanceRow.Transparency -> MenuRow("Reduce transparency", focused, value = if (opaque) "On" else "Off", showChevron = false, wrapText = true)
            AppearanceRow.NowPlaying -> MenuRow("Now Playing", focused)
            AppearanceRow.Lyrics -> MenuRow("Lyrics", focused)
            AppearanceRow.Stickers -> MenuRow("Stickers", focused)
            AppearanceRow.Finish -> MenuRow("Temas", focused)
            AppearanceRow.ResetTheme -> MenuRow("Restablecer tema", focused, showChevron = false)
            AppearanceRow.DeviceBody -> MenuRow("Device body", focused)
            AppearanceRow.VirtualDisplay -> MenuRow("Virtual display", focused)
            AppearanceRow.VolumeControl -> MenuRow("Control de volumen", focused)
        }
    }
}

private enum class BodyRow { Finish, CustomColor, Grain, Glitter, GlitterAmount, GlitterGlow, GlitterTilt, GlitterDensity, GlitterSize, GlitterOpacity }

/** Settings ▸ Appearance ▸ Device body: finish, grain and glitter. */
@Composable
fun DeviceBodyScreen(
    repository: DeviceSettingsRepository,
    onFinish: () -> Unit,
    onCustomColor: () -> Unit,
    onLevel: (AppearanceLevel) -> Unit,
) {
    val appearance by repository.appearance.collectAsStateWithLifecycle()
    val haptics = rememberPodiumHaptics()
    val modern = app.podium.core.designsystem.component.LocalModernInterface.current
    val rows = BodyRow.entries.filter {
        it != BodyRow.CustomColor && (modern || it != BodyRow.Finish)
    }
    val focus = rememberFocusListState("device-body")
    val industrial = appearance.display.isIndustrial && appearance.preset !in app.podium.core.designsystem.shell.FinishPreset.available
    val solid = !appearance.isGlass
    val glitterOn = solid && appearance.glitter.enabled
    fun level(level: AppearanceLevel) = if (level.unavailable(appearance) != null) haptics.reject() else onLevel(level)
    val activate: (Int) -> Unit = { index ->
        when (rows[index]) {
            BodyRow.Finish -> if (industrial) haptics.reject() else onFinish()
            BodyRow.CustomColor -> if (industrial) haptics.reject() else onCustomColor()
            BodyRow.Grain -> level(AppearanceLevel.Grain)
            BodyRow.Glitter -> if (!solid) haptics.reject() else {
                haptics.confirm()
                repository.setAppearance(appearance.copy(glitter = appearance.glitter.copy(enabled = !appearance.glitter.enabled)))
            }
            BodyRow.GlitterAmount -> level(AppearanceLevel.GlitterAmount)
            BodyRow.GlitterGlow -> level(AppearanceLevel.GlitterGlow)
            BodyRow.GlitterDensity -> level(AppearanceLevel.GlitterDensity)
            BodyRow.GlitterSize -> level(AppearanceLevel.GlitterSize)
            BodyRow.GlitterOpacity -> level(AppearanceLevel.GlitterOpacity)
            BodyRow.GlitterTilt -> if (!glitterOn) haptics.reject() else {
                haptics.confirm()
                repository.setAppearance(appearance.copy(glitter = appearance.glitter.copy(tilt = !appearance.glitter.tilt)))
            }
        }
    }
    ListInputEffect(focus, onActivate = activate)
    FocusList(
        items = rows,
        state = focus,
        key = { it },
        contentPadding = LocalScreenInsets.current.listPadding(),
        onActivate = activate,
        preview = { row ->
            when (row) {
                BodyRow.Finish -> appearance.baseArgb?.let { MenuPreview.Swatch(Color(it)) } ?: MenuPreview.Instrument
                BodyRow.CustomColor -> MenuPreview.Swatch(Color(appearance.customArgb))
                else -> MenuPreview.Instrument
            }
        },
        modifier = Modifier.fillMaxSize(),
    ) { row, _, focused ->
        when (row) {
            BodyRow.Finish -> MenuRow(
                "Temas",
                focused,
                // Carbon comes in blackened steel (D-101); Bone and Custom in matte black hardware (D-29).
                value = when {
                    appearance.preset in app.podium.core.designsystem.shell.FinishPreset.available -> appearance.preset.label
                    appearance.display == DisplayTheme.CARBON -> "Blackened steel"
                    industrial -> "Matte black"
                    else -> appearance.preset.label
                },
                enabled = !industrial,
                showChevron = !industrial,
            )
            BodyRow.CustomColor -> MenuRow(
                "Custom color",
                focused,
                leadingContent = { Swatch(Color(appearance.customArgb)) },
                enabled = !industrial,
                showChevron = !industrial,
            )
            BodyRow.Grain -> MenuRow("Grain", focused, value = if (solid) percent(appearance.grain) else "Solid finishes only", enabled = solid, showChevron = solid)
            BodyRow.Glitter -> MenuRow(
                "Glitter",
                focused,
                value = if (!solid) "Solid finishes only" else if (appearance.glitter.enabled) "On" else "Off",
                enabled = solid,
                showChevron = false,
            )
            BodyRow.GlitterAmount -> MenuRow("Glitter amount", focused, value = percent(appearance.glitter.amount), enabled = glitterOn, showChevron = glitterOn)
            BodyRow.GlitterGlow -> MenuRow("Glitter glow", focused, value = percent(appearance.glitter.glow), enabled = glitterOn, showChevron = glitterOn)
            // The light on the flakes follows the phone's tilt (motion sensors), or stays put.
            BodyRow.GlitterTilt -> MenuRow("Follow tilt", focused, value = if (appearance.glitter.tilt) "On" else "Off", enabled = glitterOn, showChevron = false)
            BodyRow.GlitterDensity -> MenuRow("Glitter density", focused, value = percent(appearance.glitter.density), enabled = glitterOn, showChevron = glitterOn)
            BodyRow.GlitterSize -> MenuRow("Glitter size", focused, value = percent(appearance.glitter.size), enabled = glitterOn, showChevron = glitterOn)
            BodyRow.GlitterOpacity -> MenuRow("Glitter opacity", focused, value = percent(appearance.glitter.opacity), enabled = glitterOn, showChevron = glitterOn)
        }
    }
}

private enum class DisplayRow { ColorScheme, Theme, Font, LyricsFont, LyricsTheme, LyricsBackground, Background, BackgroundColor, BackgroundOpacity, NoBackground, TextContrast }

/** Settings ▸ Appearance ▸ Virtual display: theme, font, background and contrast. */
@Composable
fun VirtualDisplayScreen(
    repository: DeviceSettingsRepository,
    imageStatus: BackgroundImageStatus,
    onTheme: () -> Unit,
    onFont: () -> Unit,
    onBackground: () -> Unit,
    onBackgroundColor: () -> Unit,
    onLevel: (AppearanceLevel) -> Unit,
    onLyricsFont: () -> Unit = {},
    onLyricsTheme: () -> Unit = {},
) {
    val appearance by repository.appearance.collectAsStateWithLifecycle()
    val light by repository.displayLight.collectAsStateWithLifecycle()
    val haptics = rememberPodiumHaptics()
    val focus = rememberFocusListState("virtual-display")
    val screen = appearance.screen
    // Carbon keeps its own display (D-101): one row says so instead of three that can't be used.
    val ownDisplay = appearance.display == app.podium.core.designsystem.theme.DisplayTheme.CARBON
    val shown = screen.backgroundFor(appearance.display)
    val shell = !app.podium.core.designsystem.component.LocalModernInterface.current
    val rows = DisplayRow.entries.filter { row ->
        if (row == DisplayRow.ColorScheme) return@filter shell
        if (shell && row in listOf(DisplayRow.LyricsFont, DisplayRow.LyricsTheme, DisplayRow.LyricsBackground)) return@filter false
        when (row) {
            DisplayRow.Background -> !ownDisplay
            DisplayRow.BackgroundColor -> false
            DisplayRow.BackgroundOpacity -> !ownDisplay && shown == DisplayBackground.IMAGE
            DisplayRow.NoBackground -> ownDisplay
            // Classic's paper only (D-100): the line theme keeps its own black sheet.
            DisplayRow.LyricsBackground -> screen.lyricsTheme == app.podium.core.designsystem.theme.LyricsTheme.CLASSIC
            else -> true
        }
    }
    val overlay = app.podium.core.designsystem.component.LocalOverlayHost.current
    val canvas = PodiumTheme.colors.canvas
    val activate: (Int) -> Unit = { index ->
        when (rows[index]) {
            DisplayRow.ColorScheme -> overlay.show(
                app.podium.core.designsystem.component.MenuSpec("Display appearance", listOf(
                    app.podium.core.designsystem.component.MenuAction("Dark") { repository.setDisplayLight(false) },
                    app.podium.core.designsystem.component.MenuAction("Light") { repository.setDisplayLight(true) },
                )),
            )
            DisplayRow.Theme -> onTheme()
            DisplayRow.Font -> onFont()
            DisplayRow.LyricsFont -> onLyricsFont()
            DisplayRow.LyricsTheme -> onLyricsTheme()
            // Classic's paper (D-100).
            DisplayRow.LyricsBackground -> {
                overlay.show(
                    app.podium.core.designsystem.component.MenuSpec(
                        "Lyrics background: ${screen.lyricsBackground.label}",
                        app.podium.core.designsystem.theme.LyricsBackground.entries.map { choice ->
                            app.podium.core.designsystem.component.MenuAction(lyricsBackgroundChoice(choice)) {
                                val current = repository.appearance.value
                                repository.setAppearance(current.copy(screen = current.screen.copy(lyricsBackground = choice)))
                            }
                        },
                    ),
                )
            }
            DisplayRow.Background -> if (ownDisplay) haptics.reject() else onBackground()
            DisplayRow.BackgroundColor -> if (ownDisplay) haptics.reject() else onBackgroundColor()
            DisplayRow.BackgroundOpacity -> if (AppearanceLevel.BackgroundOpacity.unavailable(appearance) != null) haptics.reject() else onLevel(AppearanceLevel.BackgroundOpacity)
            DisplayRow.NoBackground -> haptics.reject()
            DisplayRow.TextContrast -> {
                haptics.confirm()
                val next = if (screen.contrast == TextContrast.STANDARD) TextContrast.HIGH else TextContrast.STANDARD
                repository.setAppearance(appearance.copy(screen = screen.copy(contrast = next)))
            }
        }
    }
    ListInputEffect(focus, onActivate = activate)
    FocusList(
        items = rows,
        state = focus,
        key = { it },
        contentPadding = LocalScreenInsets.current.listPadding(),
        onActivate = activate,
        preview = { row ->
            when (row) {
                DisplayRow.BackgroundColor -> MenuPreview.Swatch(Color(screen.solidArgb))
                else -> MenuPreview.Swatch(canvas)
            }
        },
        modifier = Modifier.fillMaxSize(),
    ) { row, _, focused ->
        when (row) {
            DisplayRow.ColorScheme -> MenuRow("Display appearance", focused, value = if (light) "Light" else "Dark")
            DisplayRow.Theme -> MenuRow("Theme", focused, value = appearance.display.label)
            DisplayRow.Font -> MenuRow("Font", focused, value = screen.font.label)
            DisplayRow.LyricsFont -> MenuRow("Lyrics font", focused, value = screen.lyricsFont.label)
            DisplayRow.LyricsTheme -> MenuRow("Lyrics theme", focused, value = screen.lyricsTheme.label)
            DisplayRow.LyricsBackground -> MenuRow("Lyrics background", focused, value = screen.lyricsBackground.label, showChevron = false, wrapText = true)
            DisplayRow.Background -> MenuRow(
                "Background",
                focused,
                value = if (shown == DisplayBackground.IMAGE && imageStatus == BackgroundImageStatus.UNAVAILABLE) "Unavailable" else shown.label,
            )
            DisplayRow.BackgroundColor -> MenuRow("Background color", focused, leadingContent = { Swatch(Color(screen.solidArgb)) })
            DisplayRow.BackgroundOpacity -> MenuRow("Background opacity", focused, value = percent(screen.imageOpacity))
            DisplayRow.NoBackground -> MenuRow("Backgrounds come with Glass", focused, enabled = false, showChevron = false)
            DisplayRow.TextContrast -> MenuRow("Contrast", focused, value = screen.contrast.label, showChevron = false)
        }
    }
}

/**
 * Font picker: each face set in itself. Turning the Wheel tries it on the whole display; Center
 * keeps it, Menu puts the old one back.
 */
@Composable
fun FontScreen(repository: DeviceSettingsRepository) {
    val appearance by repository.appearance.collectAsStateWithLifecycle()
    val fonts = DisplayFont.entries
    val focus = remember { FocusListState(initialIndex = fonts.indexOf(repository.appearance.value.screen.font)) }
    PreviewWhileFocused(repository, focus) { current, index ->
        fonts.getOrNull(index)?.let { font -> if (font == current.screen.font) null else current.copy(screen = current.screen.copy(font = font)) }
    }
    val activate: (Int) -> Unit = { index ->
        val current = repository.appearance.value
        repository.setAppearance(current.copy(screen = current.screen.copy(font = fonts[index])))
        repository.setPreview(null)
    }
    ListInputEffect(focus, onActivate = activate)
    FocusList(
        items = fonts,
        state = focus,
        key = { it },
        contentPadding = LocalScreenInsets.current.listPadding(),
        onActivate = activate,
        modifier = Modifier.fillMaxSize(),
    ) { font, _, focused ->
        // The row in its own face, so the list is its own specimen.
        val preset = TypographyPreset.of(font)
        CompositionLocalProvider(LocalTypographyPreset provides preset, LocalPodiumType provides preset.type) {
            MenuRow(font.label, focused, selected = font == appearance.screen.font, showChevron = false)
        }
    }
}

/**
 * Lyrics font picker (D-50): each face set in itself, at a size where calligraphy and blackletter
 * read. Center keeps it.
 */
@Composable
fun LyricsFontScreen(repository: DeviceSettingsRepository) {
    val appearance by repository.appearance.collectAsStateWithLifecycle()
    val fonts = LyricsFont.entries
    val focus = remember { FocusListState(initialIndex = fonts.indexOf(repository.appearance.value.screen.lyricsFont)) }
    val activate: (Int) -> Unit = { index ->
        val current = repository.appearance.value
        repository.setAppearance(current.copy(screen = current.screen.copy(lyricsFont = fonts[index])))
    }
    ListInputEffect(focus, onActivate = activate)
    val display = LocalTypographyPreset.current
    FocusList(
        items = fonts,
        state = focus,
        key = { it },
        contentPadding = LocalScreenInsets.current.listPadding(),
        onActivate = activate,
        modifier = Modifier.fillMaxSize(),
    ) { font, _, focused ->
        // The row in its own face, so the list is its own specimen.
        val specimen = remember(font, display) { LyricsTypeface.of(font, display).specimen }
        CompositionLocalProvider(LocalTypographyPreset provides specimen, LocalPodiumType provides specimen.type) {
            MenuRow(font.label, focused, selected = font == appearance.screen.lyricsFont, showChevron = false)
        }
    }
}

/**
 * Lyrics theme picker (D-81): Classic (one line at a time, inverting the display) or Continuous
 * line (one ivory line writing the words by hand). Center keeps it; the lyrics screen changes the
 * next time it draws — the music, its position and the queue are untouched.
 */
@Composable
fun LyricsThemeScreen(repository: DeviceSettingsRepository) {
    val appearance by repository.appearance.collectAsStateWithLifecycle()
    val haptics = rememberPodiumHaptics()
    val themes = LyricsTheme.entries
    val focus = remember { FocusListState(initialIndex = themes.indexOf(repository.appearance.value.screen.lyricsTheme)) }
    val activate: (Int) -> Unit = { index ->
        haptics.confirm()
        val current = repository.appearance.value
        repository.setAppearance(current.copy(screen = current.screen.copy(lyricsTheme = themes[index])))
    }
    ListInputEffect(focus, onActivate = activate)
    FocusList(
        items = themes,
        state = focus,
        key = { it },
        contentPadding = LocalScreenInsets.current.listPadding(),
        onActivate = activate,
        modifier = Modifier.fillMaxSize(),
    ) { theme, _, focused ->
        MenuRow(theme.label, focused, selected = theme == appearance.screen.lyricsTheme, showChevron = false)
    }
}

private enum class BackgroundRow { None, Solid, Image, ChooseImage }

/**
 * Background picker: None (the theme's own display), Solid (the background colour), or a picture
 * chosen with the system photo picker — no storage permission. A picture that can no longer be
 * read shows the solid colour instead and says so here.
 */
@Composable
fun BackgroundScreen(repository: DeviceSettingsRepository, imageStatus: BackgroundImageStatus, onChooseImage: () -> Unit) {
    val appearance by repository.appearance.collectAsStateWithLifecycle()
    val haptics = rememberPodiumHaptics()
    val screen = appearance.screen
    val hasImage = screen.imageUri != null
    val rows = BackgroundRow.entries.filter { it != BackgroundRow.ChooseImage || hasImage }
    val focus = remember {
        FocusListState(
            initialIndex = when (repository.appearance.value.screen.background) {
                DisplayBackground.NONE -> 0
                DisplayBackground.SOLID -> 1
                DisplayBackground.IMAGE -> 2
            },
        )
    }
    fun choice(row: BackgroundRow): DisplayBackground? = when (row) {
        BackgroundRow.None -> DisplayBackground.NONE
        BackgroundRow.Solid -> DisplayBackground.SOLID
        BackgroundRow.Image -> if (hasImage) DisplayBackground.IMAGE else null
        BackgroundRow.ChooseImage -> null
    }
    PreviewWhileFocused(repository, focus) { current, index ->
        rows.getOrNull(index)?.let(::choice)?.let { bg -> if (bg == current.screen.background) null else current.copy(screen = current.screen.copy(background = bg)) }
    }
    val activate: (Int) -> Unit = { index ->
        val row = rows[index]
        val bg = choice(row)
        when {
            bg != null -> {
                haptics.confirm()
                val current = repository.appearance.value
                repository.setAppearance(current.copy(screen = current.screen.copy(background = bg)))
                repository.setPreview(null)
            }
            else -> onChooseImage()
        }
    }
    ListInputEffect(focus, onActivate = activate)
    FocusList(
        items = rows,
        state = focus,
        key = { it },
        contentPadding = LocalScreenInsets.current.listPadding(),
        onActivate = activate,
        preview = { row -> if (row == BackgroundRow.Solid) MenuPreview.Swatch(Color(screen.solidArgb)) else MenuPreview.None },
        modifier = Modifier.fillMaxSize(),
    ) { row, _, focused ->
        when (row) {
            BackgroundRow.None -> MenuRow("None", focused, selected = screen.background == DisplayBackground.NONE, showChevron = false)
            BackgroundRow.Solid -> MenuRow(
                "Solid",
                focused,
                leadingContent = { Swatch(Color(screen.solidArgb)) },
                selected = screen.background == DisplayBackground.SOLID,
                showChevron = false,
            )
            BackgroundRow.Image -> MenuRow(
                if (hasImage) "Picture" else "Choose a picture",
                focused,
                value = if (hasImage && imageStatus == BackgroundImageStatus.UNAVAILABLE) "Unavailable" else null,
                selected = hasImage && screen.background == DisplayBackground.IMAGE,
                showChevron = !hasImage,
            )
            BackgroundRow.ChooseImage -> MenuRow("Choose another picture", focused)
        }
    }
}

/**
 * Tries the focused choice on the device while a picker is open ([choose] returns the appearance to
 * preview, or null for "as it is"); the preview ends when the picker closes.
 */
@Composable
internal fun PreviewWhileFocused(
    repository: DeviceSettingsRepository,
    focus: FocusListState,
    choose: (current: DeviceAppearance, index: Int) -> DeviceAppearance?,
) {
    if (LocalMiniature.current) return
    LaunchedEffect(focus) {
        snapshotFlow { focus.focusedIndex }.collect { index -> repository.setPreview(choose(repository.appearance.value, index)) }
    }
    DisposableEffect(Unit) { onDispose { repository.setPreview(null) } }
}

/** A level (0–1) adjusted with the Wheel and previewed on the device as you turn; Center keeps it. */
@Composable
fun LevelScreen(repository: DeviceSettingsRepository, level: AppearanceLevel) {
    val colors = PodiumTheme.colors
    val type = PodiumTheme.type
    val insets = LocalScreenInsets.current
    val haptics = rememberPodiumHaptics()
    val appearance = remember { repository.appearance.value }
    var value by remember { mutableFloatStateOf(level.read(appearance)) }
    if (!LocalMiniature.current) DisposableEffect(Unit) { onDispose { repository.setPreview(null) } }
    val blocked = level.unavailable(appearance)
    if (blocked != null) {
        Box(Modifier.fillMaxSize().padding(top = insets.top, bottom = insets.bottom), contentAlignment = Alignment.Center) {
            MessageState(PodiumSymbol.Settings, blocked.first, blocked.second)
        }
        return
    }
    InputTargetEffect(WheelContext.VOLUME) { input ->
        when (input) {
            is PodiumInput.Rotate -> {
                val next = (value + input.detents * level.step).coerceIn(0f, 1f)
                if (next == value) haptics.boundary()
                value = next
                repository.setPreview(level.write(appearance, value))
                true
            }
            is PodiumInput.Press -> if (input.button == WheelButton.CENTER) {
                repository.setAppearance(level.write(appearance, value))
                repository.setPreview(null)
                haptics.confirm()
                true
            } else false
            else -> false
        }
    }
    Column(
        Modifier.fillMaxSize().padding(top = insets.top, bottom = insets.bottom).padding(horizontal = Spacing.xxl),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PodiumText(percent(value), type.largeTitle, colors.labelPrimary)
        Spacer(Modifier.height(Spacing.l))
        ProgressBar({ value }, running = false, emphasized = true)
        Spacer(Modifier.height(Spacing.l))
        PodiumText(
            uiText("Turn the wheel to adjust. Press the center to keep it."),
            type.footnote,
            colors.labelSecondary,
            maxLines = 2,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

internal fun percent(value: Float) = "${(value * 100).roundToInt()}%"

/** A choice in the lyrics background menu (D-100). */
private fun lyricsBackgroundChoice(choice: app.podium.core.designsystem.theme.LyricsBackground): String = when (choice) {
    app.podium.core.designsystem.theme.LyricsBackground.AUTOMATIC -> "Automatic: turns with each line"
    app.podium.core.designsystem.theme.LyricsBackground.BLACK -> "Always black"
    app.podium.core.designsystem.theme.LyricsBackground.WHITE -> "Always white"
}

/** Live hardware choices; switching designs never overwrites the capsule's remembered position. */
@Composable
fun VolumeControlScreen(repository: DeviceSettingsRepository) {
    val copyLanguage = LocalAppLanguage.current
    val settings by repository.volumeControl.collectAsStateWithLifecycle()
    val overlay = app.podium.core.designsystem.component.LocalOverlayHost.current
    val designs = VolumeControlDesign.entries
    val positions = VolumeControlPosition.entries
    val styles = app.podium.core.designsystem.shell.DigitalVolumeStyle.entries
    val digital = settings.design == VolumeControlDesign.CAPSULE
    val rows = listOf("type") + if (digital) listOf("position", "style", "color", "light", "idle") else emptyList()
    val colors: List<Pair<String, Int?>> = listOf("Automático" to null, "Azul hielo" to 0xFF8ECDF5.toInt(),
        "Ámbar" to 0xFFFFCB72.toInt(), "Verde LCD" to 0xFFACD49B.toInt(), "Coral" to 0xFFFF9C9C.toInt(), "Blanco" to 0xFFF5F4EB.toInt())
    fun show(title: String, actions: List<Pair<String, () -> Unit>>) {
        overlay.show(app.podium.core.designsystem.component.MenuSpec(title, actions.map { (label, action) ->
            app.podium.core.designsystem.component.MenuAction(label, onSelect = action)
        }))
    }
    val focus = rememberFocusListState("volume-control")
    val activate: (Int) -> Unit = { index ->
        val current = repository.volumeControl.value
        val key = rows.getOrNull(index)
        when {
            key == "type" -> show("Control type", designs.map { d -> d.label to { repository.setVolumeControl(repository.volumeControl.value.copy(design = d)) } })
            key == "position" -> show("Position", positions.map { p -> p.label to { repository.setVolumeControl(repository.volumeControl.value.copy(capsulePosition = p)) } })
            key == "style" -> show("Display style", styles.map { v -> v.label to { repository.setVolumeControl(repository.volumeControl.value.copy(digitalStyle = v)) } })
            key?.startsWith("design:") == true -> repository.setVolumeControl(current.copy(design = designs.first { "design:${it.name}" == key }))
            key?.startsWith("position:") == true -> repository.setVolumeControl(current.copy(capsulePosition = positions.first { "position:${it.name}" == key }))
            key?.startsWith("style:") == true -> repository.setVolumeControl(current.copy(digitalStyle = styles.first { "style:${it.name}" == key }))
            key == "color" -> show("Color de los indicadores", colors.map { (label, argb) -> label to {
                repository.setVolumeControl(repository.volumeControl.value.copy(indicatorArgb = argb))
            } })
            key == "light" -> show("Iluminación interna", listOf(0, 25, 50, 75, 100).map { value -> "$value %" to {
                repository.setVolumeControl(repository.volumeControl.value.copy(illumination = value / 100f))
            } })
            key == "idle" -> show("Opacidad en reposo", listOf(10, 20, 35, 50, 70, 100).map { value -> "$value %" to {
                repository.setVolumeControl(repository.volumeControl.value.copy(idleOpacity = value / 100f))
            } })
        }
    }
    ListInputEffect(focus, onActivate = activate)
    FocusList(items = rows, state = focus, key = { it },
        contentPadding = LocalScreenInsets.current.listPadding(), onActivate = activate,
        modifier = Modifier.fillMaxSize()) { key, _, focused ->
        val design = designs.firstOrNull { "design:${it.name}" == key }
        val position = positions.firstOrNull { "position:${it.name}" == key }
        val style = styles.firstOrNull { "style:${it.name}" == key }
        val label = design?.label ?: position?.label ?: style?.label ?: when (key) {
            "type" -> "Control type"
            "position" -> "Position"
            "style" -> "Display style"
            "color" -> "Color de los indicadores"
            "light" -> "Iluminación interna"
            else -> "Opacidad en reposo"
        }
        val selected = when {
            design != null -> settings.design == design
            position != null -> settings.capsulePosition == position
            style != null -> settings.digitalStyle == style
            else -> false
        }
        val value = when (key) {
            "type" -> settings.design.label
            "position" -> settings.capsulePosition.label
            "style" -> settings.digitalStyle.label
            "color" -> colors.firstOrNull { it.second == settings.indicatorArgb }?.first ?: "Manual"
            "light" -> "${(settings.illumination * 100).roundToInt()} %"
            "idle" -> "${(settings.idleOpacity * 100).roundToInt()} %"
            else -> null
        }
        MenuRow(label, focused, modifier = Modifier.semantics { if (selected) stateDescription = copyLanguage.text("Seleccionado") },
            value = value, selected = selected, showChevron = key in listOf("type", "position", "style", "color", "light", "idle"))
    }
}
