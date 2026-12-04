package app.podium

import app.podium.core.designsystem.shell.ShellPlaybackLayout
import app.podium.core.designsystem.shell.VolumeControlSettings
import app.podium.core.designsystem.shell.VolumeControlDesign
import app.podium.core.designsystem.shell.VolumeControlPosition

import android.content.Context
import androidx.core.content.edit
import app.podium.core.designsystem.shell.DeviceAppearance
import app.podium.core.designsystem.shell.FinishPreset
import app.podium.core.designsystem.shell.Glitter
import app.podium.core.designsystem.theme.DisplayBackground
import app.podium.core.designsystem.theme.DisplayTheme
import app.podium.core.designsystem.theme.LyricsTheme
import app.podium.core.designsystem.theme.TextContrast
import app.podium.core.designsystem.theme.VirtualDisplay
import app.podium.core.designsystem.type.DisplayFont
import app.podium.core.designsystem.type.LyricsFont
import app.podium.core.interaction.HapticProfile
import app.podium.feature.settings.DeviceSettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Device settings in a small private SharedPreferences file (a few scalars; no database needed). */
internal abstract class SharedPrefsDeviceSettings(context: Context) : DeviceSettingsRepository {

    private val prefs = context.getSharedPreferences("opus_vintage_device", Context.MODE_PRIVATE)

    init {
        if (prefs.contains("shell_rendering")) prefs.edit { remove("shell_rendering") }
    }

    internal fun eqPanelMode(): String? = prefs.getString("eq_panel_mode", null)
    internal fun setEqPanelMode(value: String) { prefs.edit { putString("eq_panel_mode", value) } }

    private val _shellReduceTransparency = MutableStateFlow(prefs.getBoolean("shell_reduce_transparency", false))
    override val shellReduceTransparency = _shellReduceTransparency.asStateFlow()
    override fun setShellReduceTransparency(value: Boolean) { prefs.edit { putBoolean("shell_reduce_transparency", value) }; _shellReduceTransparency.value = value }

    private val _shellPlaybackLayout = MutableStateFlow(
        ShellPlaybackLayout.entries.firstOrNull { it.name == prefs.getString("shell_playback_layout", null) }
            ?: ShellPlaybackLayout.SIDE_BY_SIDE,
    )
    override val shellPlaybackLayout = _shellPlaybackLayout.asStateFlow()

    override fun setShellPlaybackLayout(value: ShellPlaybackLayout) {
        _shellPlaybackLayout.value = value
        prefs.edit().putString("shell_playback_layout", value.name).apply()
    }

    private val _displayLight = MutableStateFlow(prefs.getBoolean("display_light", false))
    override val displayLight = _displayLight.asStateFlow()
    override fun setDisplayLight(value: Boolean) {
        prefs.edit { putBoolean("display_light", value) }
        _displayLight.value = value
    }

    private val _volumeControl = MutableStateFlow(VolumeControlSettings(
        design = enumOf(prefs.getString("volume_control_design", null), VolumeControlDesign.CAPSULE),
        capsulePosition = enumOf(prefs.getString("volume_capsule_position", null), VolumeControlPosition.ABOVE_WHEEL),
        digitalStyle = enumOf(prefs.getString("volume_digital_style", null), app.podium.core.designsystem.shell.DigitalVolumeStyle.RETRO_LCD),
        indicatorArgb = if (prefs.contains("volume_indicator_argb")) prefs.getInt("volume_indicator_argb", 0) or 0xFF000000.toInt() else null,
        illumination = prefs.getFloat("volume_illumination", 0.45f).coerceIn(0f, 1f),
        idleOpacity = prefs.getFloat("volume_idle_opacity", 0.20f).coerceIn(0.08f, 1f),
    ))
    override val volumeControl = _volumeControl.asStateFlow()
    override fun setVolumeControl(value: VolumeControlSettings) {
        val value = value.copy(illumination = value.illumination.coerceIn(0f, 1f),
            idleOpacity = value.idleOpacity.coerceIn(0.08f, 1f), indicatorArgb = value.indicatorArgb?.or(0xFF000000.toInt()))
        _volumeControl.value = value
        prefs.edit {
            putString("volume_control_design", value.design.name)
            putString("volume_capsule_position", value.capsulePosition.name)
            putString("volume_digital_style", value.digitalStyle.name)
            value.indicatorArgb?.let { putInt("volume_indicator_argb", it) } ?: remove("volume_indicator_argb")
            putFloat("volume_illumination", value.illumination.coerceIn(0f, 1f))
            putFloat("volume_idle_opacity", value.idleOpacity.coerceIn(0.08f, 1f))
        }
    }

    private val restoredFinish = FinishPreset.restore(prefs.getString(KEY_FINISH, null)).also { finish ->
        // Migrate only the finish key: display, volume, sound and playback preferences stay intact.
        if (prefs.getString(KEY_FINISH, null) != finish.name) prefs.edit { putString(KEY_FINISH, finish.name) }
    }
    private val _appearance = MutableStateFlow(
        DeviceAppearance(
            preset = restoredFinish,
            customArgb = prefs.getInt(KEY_CUSTOM, DeviceAppearance.DEFAULT_CUSTOM),
            grain = prefs.getFloat(KEY_GRAIN, DeviceAppearance.DEFAULT_GRAIN),
            display = prefs.getString(KEY_DISPLAY, null)
                ?.let { name -> DisplayTheme.entries.firstOrNull { it.name == name && it != DisplayTheme.CUSTOM } }
                ?: DisplayTheme.GLASS,
            glitter = Glitter(
                enabled = prefs.getBoolean(KEY_GLITTER, false),
                amount = prefs.getFloat(KEY_GLITTER_AMOUNT, Glitter.DEFAULT_AMOUNT).coerceIn(0f, 1f),
                density = prefs.getFloat(KEY_GLITTER_DENSITY, Glitter.DEFAULT_DENSITY).coerceIn(0f, 1f),
                size = prefs.getFloat(KEY_GLITTER_SIZE, Glitter.DEFAULT_SIZE).coerceIn(0f, 1f),
                opacity = prefs.getFloat(KEY_GLITTER_OPACITY, Glitter.DEFAULT_OPACITY).coerceIn(0f, 1f),
                glow = prefs.getFloat(KEY_GLITTER_GLOW, Glitter.DEFAULT_GLOW).coerceIn(0f, 1f),
                tilt = prefs.getBoolean(KEY_GLITTER_TILT, true),
            ),
            screen = VirtualDisplay(
                font = enumOf(prefs.getString(KEY_DISPLAY_FONT, null), DisplayFont.CLASSIC),
                lyricsFont = enumOf(prefs.getString(KEY_LYRICS_FONT, null), LyricsFont.SAME_AS_DISPLAY),
                lyricsTheme = enumOf(prefs.getString(KEY_LYRICS_THEME, null), LyricsTheme.CLASSIC),
                lyricsBackground = enumOf(prefs.getString(KEY_LYRICS_BACKGROUND, null), app.podium.core.designsystem.theme.LyricsBackground.AUTOMATIC),
                background = enumOf(prefs.getString(KEY_DISPLAY_BACKGROUND, null), DisplayBackground.NONE),
                solidArgb = prefs.getInt(KEY_DISPLAY_SOLID, VirtualDisplay.DEFAULT_SOLID) or OPAQUE,
                imageUri = prefs.getString(KEY_DISPLAY_IMAGE, null),
                imageOpacity = prefs.getFloat(KEY_DISPLAY_IMAGE_OPACITY, VirtualDisplay.DEFAULT_IMAGE_OPACITY).coerceIn(0f, 1f),
                contrast = enumOf(prefs.getString(KEY_DISPLAY_CONTRAST, null), TextContrast.STANDARD),
            ),
        ),
    )
    override val appearance: StateFlow<DeviceAppearance> = _appearance.asStateFlow()

    private val _preview = MutableStateFlow<DeviceAppearance?>(null)
    override val preview: StateFlow<DeviceAppearance?> = _preview.asStateFlow()

    private val _startupSound = MutableStateFlow(prefs.getBoolean(KEY_SOUND, true))
    override val startupSound: StateFlow<Boolean> = _startupSound.asStateFlow()

    // The profile (D-105); before it, a switch: off stays off, on becomes Balanced.
    private val _hapticProfile = MutableStateFlow(
        prefs.getString(KEY_HAPTIC_PROFILE, null)?.let { saved -> HapticProfile.entries.firstOrNull { it.name == saved } }
            ?: if (prefs.getBoolean(KEY_HAPTICS, true)) HapticProfile.BALANCED else HapticProfile.OFF,
    )
    override val hapticProfile: StateFlow<HapticProfile> = _hapticProfile.asStateFlow()

    private val _clicks = MutableStateFlow(prefs.getBoolean(KEY_CLICKS, false))
    override val clicks: StateFlow<Boolean> = _clicks.asStateFlow()

    override val onlineRecommendations = MutableStateFlow(false)
    override val avoidRepeats = MutableStateFlow(false)
    override val stayInPodium = MutableStateFlow(true)
    override fun setOnlineRecommendations(enabled: Boolean) = Unit
    override fun setAvoidRepeats(enabled: Boolean) = Unit
    override fun setStayInPodium(enabled: Boolean) = Unit

    private val _onlineLyrics = MutableStateFlow(prefs.getBoolean(KEY_ONLINE_LYRICS, false))
    override val onlineLyrics: StateFlow<Boolean> = _onlineLyrics.asStateFlow()

    override fun setOnlineLyrics(enabled: Boolean) {
        _onlineLyrics.value = enabled
        prefs.edit { putBoolean(KEY_ONLINE_LYRICS, enabled) }
    }

    private val _podiumKeyboard = MutableStateFlow(prefs.getBoolean(KEY_PODIUM_KEYBOARD, true))
    override val podiumKeyboard: StateFlow<Boolean> = _podiumKeyboard.asStateFlow()

    override fun setPodiumKeyboard(enabled: Boolean) {
        _podiumKeyboard.value = enabled
        prefs.edit { putBoolean(KEY_PODIUM_KEYBOARD, enabled) }
    }

    private val _immersive = MutableStateFlow(prefs.getBoolean(KEY_IMMERSIVE, false))
    override val immersive: StateFlow<Boolean> = _immersive.asStateFlow()

    override fun setImmersive(enabled: Boolean) {
        _immersive.value = enabled
        prefs.edit { putBoolean(KEY_IMMERSIVE, enabled) }
    }

    private val _titleBarBattery = MutableStateFlow(prefs.getBoolean(KEY_TITLE_BAR_BATTERY, true))
    override val titleBarBattery: StateFlow<Boolean> = _titleBarBattery.asStateFlow()

    override fun setTitleBarBattery(shown: Boolean) {
        _titleBarBattery.value = shown
        prefs.edit { putBoolean(KEY_TITLE_BAR_BATTERY, shown) }
    }

    // Legacy saved auto-hide values are ignored. The tray remains available after idle.
    override val hideNowPlayingTray: StateFlow<Boolean> = MutableStateFlow(false).asStateFlow()

    override fun setHideNowPlayingTray(enabled: Boolean) {
        prefs.edit { remove(KEY_HIDE_TRAY) }
    }

    private val _nostalgicNowPlaying = MutableStateFlow(
        when (prefs.getString(KEY_NOW_PLAYING_MODE, null)) {
            "NEW" -> false
            "SPECTRUM" -> true
            else -> prefs.getBoolean(KEY_NOSTALGIC, true).also { spectrum ->
                if (prefs.contains(KEY_NOSTALGIC)) prefs.edit { putString(KEY_NOW_PLAYING_MODE, modeName(spectrum)) }
            }
        },
    )
    override val nostalgicNowPlaying: StateFlow<Boolean> = _nostalgicNowPlaying.asStateFlow()

    override fun setNostalgicNowPlaying(enabled: Boolean) {
        _nostalgicNowPlaying.value = enabled
        prefs.edit { putString(KEY_NOW_PLAYING_MODE, modeName(enabled)) }
    }

    private fun modeName(spectrum: Boolean) = if (spectrum) "SPECTRUM" else "NEW"

    override fun setHapticProfile(profile: HapticProfile) {
        _hapticProfile.value = profile
        prefs.edit { putString(KEY_HAPTIC_PROFILE, profile.name) }
    }

    override fun setClicks(enabled: Boolean) {
        _clicks.value = enabled
        prefs.edit { putBoolean(KEY_CLICKS, enabled) }
    }

    override fun setDisplayTheme(theme: DisplayTheme) {
        setAppearance(_appearance.value.copy(display = theme))
        prefs.edit { putString(KEY_DISPLAY, theme.name) }
    }

    override fun setAppearance(appearance: DeviceAppearance) {
        val appearance = appearance.copy(preset = FinishPreset.restore(appearance.preset.name))
        _appearance.value = appearance
        prefs.edit {
            putString(KEY_FINISH, appearance.preset.name)
            putInt(KEY_CUSTOM, appearance.customArgb)
            putFloat(KEY_GRAIN, appearance.grain)
            if (prefs.getString(KEY_DISPLAY, null) != DisplayTheme.CUSTOM.name || appearance.display != DisplayTheme.GLASS) {
                putString(KEY_DISPLAY, appearance.display.name)
            }
            with(appearance.glitter) {
                putBoolean(KEY_GLITTER, enabled)
                putFloat(KEY_GLITTER_AMOUNT, amount)
                putFloat(KEY_GLITTER_DENSITY, density)
                putFloat(KEY_GLITTER_SIZE, size)
                putFloat(KEY_GLITTER_OPACITY, opacity)
                putFloat(KEY_GLITTER_GLOW, glow)
                putBoolean(KEY_GLITTER_TILT, tilt)
                remove(KEY_GLITTER_ANIMATED) // replaced by tilt (D-44)
            }
            with(appearance.screen) {
                putString(KEY_DISPLAY_FONT, font.name)
                putString(KEY_LYRICS_FONT, lyricsFont.name)
                putString(KEY_LYRICS_THEME, lyricsTheme.name)
                putString(KEY_LYRICS_BACKGROUND, lyricsBackground.name)
                putString(KEY_DISPLAY_BACKGROUND, background.name)
                putInt(KEY_DISPLAY_SOLID, solidArgb)
                // A reference only, never the picture itself (PODIUM_CUSTOMIZATION.md §7).
                if (imageUri != null) putString(KEY_DISPLAY_IMAGE, imageUri) else remove(KEY_DISPLAY_IMAGE)
                putFloat(KEY_DISPLAY_IMAGE_OPACITY, imageOpacity)
                putString(KEY_DISPLAY_CONTRAST, contrast.name)
            }
        }
    }

    override fun setPreview(appearance: DeviceAppearance?) {
        _preview.value = appearance
    }

    override fun setStartupSound(enabled: Boolean) {
        _startupSound.value = enabled
        prefs.edit { putBoolean(KEY_SOUND, enabled) }
    }

    private companion object {
        const val KEY_FINISH = "finish"
        const val KEY_CUSTOM = "custom_argb"
        const val KEY_GRAIN = "grain"
        const val KEY_SOUND = "startup_sound"
        const val KEY_HIDE_TRAY = "hide_now_playing_tray"
        const val KEY_NOSTALGIC = "nostalgic_now_playing"
        const val KEY_NOW_PLAYING_MODE = "now_playing_mode"
        const val KEY_DISPLAY = "display_theme"
        const val KEY_HAPTICS = "haptics"
        const val KEY_HAPTIC_PROFILE = "haptic_profile"
        const val KEY_CLICKS = "clicks"
        const val KEY_ONLINE_LYRICS = "online_lyrics"
        const val KEY_PODIUM_KEYBOARD = "podium_keyboard"
        const val KEY_IMMERSIVE = "immersive"
        const val KEY_TITLE_BAR_BATTERY = "title_bar_battery"
        const val KEY_GLITTER = "glitter"
        const val KEY_GLITTER_AMOUNT = "glitter_amount"
        const val KEY_GLITTER_DENSITY = "glitter_density"
        const val KEY_GLITTER_SIZE = "glitter_size"
        const val KEY_GLITTER_OPACITY = "glitter_opacity"
        const val KEY_GLITTER_ANIMATED = "glitter_animated"
        const val KEY_GLITTER_GLOW = "glitter_glow"
        const val KEY_GLITTER_TILT = "glitter_tilt"
        const val KEY_DISPLAY_FONT = "display_font"
        const val KEY_LYRICS_FONT = "lyrics_font"
        const val KEY_LYRICS_THEME = "lyrics_theme"
        const val KEY_LYRICS_BACKGROUND = "lyrics_background"
        const val KEY_DISPLAY_BACKGROUND = "display_background"
        const val KEY_DISPLAY_SOLID = "display_solid"
        const val KEY_DISPLAY_IMAGE = "display_image_uri"
        const val KEY_DISPLAY_IMAGE_OPACITY = "display_image_opacity"
        const val KEY_DISPLAY_CONTRAST = "display_contrast"
        const val OPAQUE = 0xFF000000.toInt()

        inline fun <reified E : Enum<E>> enumOf(name: String?, default: E): E =
            name?.let { n -> enumValues<E>().firstOrNull { it.name == n } } ?: default
    }
}
