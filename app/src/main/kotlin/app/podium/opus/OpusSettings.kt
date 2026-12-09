package app.podium.opus

import android.app.Activity
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.Preferences
import app.podium.SharedPrefsDeviceSettings
import app.podium.core.designsystem.i18n.AppLanguage
import app.podium.player.api.AudioEffects
import app.podium.player.api.EqualizerMode
import app.podium.player.api.EqualizerPreset
import app.podium.player.api.EqualizerSettings
import app.podium.player.api.SoundEffect
import com.mochyy.mochymusic.constants.CrossfadeDurationKey
import com.mochyy.mochymusic.constants.CrossfadeEnabledKey
import com.mochyy.mochymusic.constants.CrossmixMode
import com.mochyy.mochymusic.constants.CrossmixModeKey
import com.mochyy.mochymusic.constants.InfiniteQueueKey
import com.mochyy.mochymusic.constants.DisableBlurKey
import com.mochyy.mochymusic.constants.EnableElementBlurAnimatorKey
import com.mochyy.mochymusic.utils.get
import kotlinx.coroutines.flow.distinctUntilChanged
import com.mochyy.mochymusic.constants.transitionModeOf
import com.mochyy.mochymusic.eq.EqSettings
import com.mochyy.mochymusic.eq.ReverbPresets
import com.mochyy.mochymusic.eq.audio.ResponseCurve
import com.mochyy.mochymusic.eq.audio.SpatialMode
import com.mochyy.mochymusic.eq.data.ParametricEQ
import com.mochyy.mochymusic.eq.data.FilterType
import com.mochyy.mochymusic.eq.data.ParametricEQBand
import com.mochyy.mochymusic.i18n.AppLanguage as OpusLanguage
import com.mochyy.mochymusic.playback.PlayerConnection
import com.mochyy.mochymusic.utils.dataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

internal class OpusVintageSettings(
    private val activity: Activity,
    private val connection: PlayerConnection,
    private val scope: CoroutineScope,
) : SharedPrefsDeviceSettings(activity) {
    private val store = connection.service.audioLab
    private val mode = MutableStateFlow(EqualizerMode.entries.firstOrNull { it.name == eqPanelMode() } ?: EqualizerMode.BASIC)

    private val equalizer = combine(store.eq, mode, ::readEqualizer)
    private val crossfade = activity.dataStore.data.map(::vintageTransition)
    private val sound = combine(store.reverb, store.spatial, store.eightD) { reverb, spatial, orbit ->
        when {
            orbit.enabled -> SoundEffect.ORBIT
            reverb.enabled && reverb.presetId == "hall" -> SoundEffect.HALL
            spatial.enabled && spatial.mode == SpatialMode.Crossfeed -> SoundEffect.CAR
            else -> SoundEffect.NONE
        }
    }
    override val effects = combine(equalizer, crossfade, sound) { eq, transition, effect ->
        AudioEffects(eq, transition.seconds.roundToInt(), effect, transition.description)
    }
        .stateIn(scope, SharingStarted.Eagerly, AudioEffects(equalizer = readEqualizer(store.eq.value, mode.value)))

    override fun setEqualizerMode(mode: EqualizerMode) {
        setEqPanelMode(mode.name)
        this.mode.value = mode
    }

    override fun setEqualizer(settings: EqualizerSettings) {
        store.updateEq { existing ->
            val shown = readEqualizer(existing, settings.mode)
            val changed = settings.gainsDb != shown.gainsDb
            if (!changed) existing.copy(enabled = settings.enabled)
            else {
                val nodes = if (settings.preset != EqualizerPreset.CUSTOM) {
                    settings.mode.frequenciesHz.zip(settings.gainsDb).map { (frequency, gain) ->
                        ParametricEQBand(frequency.toDouble(), gain.toDouble())
                    }
                } else editedVintageBands(existing.nodes, shown, settings)
                existing.copy(enabled = settings.enabled, presetId = null, nodes = nodes)
            }
        }
    }

    override fun setCrossfade(seconds: Int) {
        require(seconds in AudioEffects.CROSSFADE_CHOICES)
        scope.launch {
            activity.dataStore.edit { prefs ->
                prefs[CrossmixModeKey] = if (seconds == 0) CrossmixMode.OFF.name else CrossmixMode.MANUAL_CROSSFADE.name
                prefs[CrossfadeEnabledKey] = seconds > 0
                if (seconds > 0) prefs[CrossfadeDurationKey] = seconds.toFloat()
            }
        }
    }

    override fun setSoundEffect(effect: SoundEffect) {
        store.updateEightD { it.copy(enabled = effect == SoundEffect.ORBIT) }
        store.updateReverb {
            if (effect == SoundEffect.HALL) it.withPreset(ReverbPresets.All.first { p -> p.id == "hall" }).copy(enabled = true)
            else if (it.presetId == "hall") it.copy(enabled = false)
            else it
        }
        store.updateSpatial {
            if (effect == SoundEffect.CAR) it.copy(enabled = true, mode = SpatialMode.Crossfeed)
            else if (it.mode == SpatialMode.Crossfeed) it.copy(enabled = false)
            else it
        }
    }

    override val autoplay = activity.dataStore.data.map { it[InfiniteQueueKey] ?: true }
        .stateIn(scope, SharingStarted.Eagerly, true)

    override fun setAutoplay(enabled: Boolean) = connection.setInfiniteQueueEnabled(enabled)

    override val animations = activity.dataStore.data.map { it[EnableElementBlurAnimatorKey] ?: true }
        .distinctUntilChanged()
        .stateIn(scope, SharingStarted.WhileSubscribed(), activity.dataStore[EnableElementBlurAnimatorKey] ?: true)

    override fun setAnimations(enabled: Boolean) {
        scope.launch { activity.dataStore.edit { it[EnableElementBlurAnimatorKey] = enabled } }
    }

    override val blur = activity.dataStore.data.map { it[DisableBlurKey] != true }
        .distinctUntilChanged()
        .stateIn(scope, SharingStarted.WhileSubscribed(), activity.dataStore[DisableBlurKey] != true)

    override fun setBlur(enabled: Boolean) {
        scope.launch { activity.dataStore.edit { it[DisableBlurKey] = !enabled } }
    }

    override val language = MutableStateFlow(AppLanguage.fromResources(activity.resources))
    fun updateLanguage(resources: android.content.res.Resources) {
        val tag = resources.configuration.locales[0]?.toLanguageTag()
        if (tag != language.value.tag) language.value = AppLanguage.fromResources(resources)
    }

    override fun setLanguage(language: AppLanguage) {
        scope.launch { OpusLanguage.select(activity, language.tag) }
    }
}

internal fun readEqualizer(eq: EqSettings, mode: EqualizerMode): EqualizerSettings {
    val frequencies = mode.frequenciesHz.map(Int::toDouble).toDoubleArray()
    val exact = eq.nodes.size == frequencies.size && eq.nodes.zip(frequencies.asList()).all { (band, frequency) ->
        band.frequency == frequency && band.enabled && band.filterType == FilterType.PK
    }
    val gains = (if (exact) eq.nodes.map { it.gain } else ResponseCurve(frequencies).response(eq.nodes).toList())
        .map { it.toFloat().coerceIn(-EqualizerSettings.MAX_GAIN_DB, EqualizerSettings.MAX_GAIN_DB) }
    return EqualizerSettings(eq.enabled, EqualizerPreset.matching(gains, mode) ?: EqualizerPreset.CUSTOM, mode, gains)
}


internal data class VintageTransition(val seconds: Float, val description: String? = null)

internal fun vintageTransition(prefs: Preferences): VintageTransition = when (transitionModeOf(prefs)) {
    CrossmixMode.AUTO_CROSSFADE -> VintageTransition(5f, "Auto (5 s)")
    CrossmixMode.CROSSMIX -> VintageTransition(0f, "Crossmix")
    CrossmixMode.OFF -> VintageTransition(0f)
    CrossmixMode.MANUAL_CROSSFADE -> {
        val duration = (prefs[CrossfadeDurationKey] ?: 5f).coerceIn(1f, 30f)
        VintageTransition(duration, if (duration == duration.roundToInt().toFloat()) null else "$duration s")
    }
}

internal fun editedVintageBands(
    nodes: List<ParametricEQBand>,
    original: EqualizerSettings,
    edited: EqualizerSettings,
): List<ParametricEQBand> {
    val result = nodes.toMutableList()
    edited.mode.frequenciesHz.forEachIndexed { index, hz ->
        val delta = edited.gainsDb[index] - original.gainsDb[index]
        if (delta == 0f) return@forEachIndexed
        val frequency = hz.toDouble()
        val existing = result.indexOfFirst { it.frequency == frequency && it.enabled && it.filterType == FilterType.PK }
        if (existing >= 0) {
            val band = result[existing]
            result[existing] = band.copy(gain = (band.gain + delta).coerceIn(-12.0, 12.0))
        } else if (result.size < ParametricEQ.MAX_BANDS) {
            result += ParametricEQBand(frequency, delta.toDouble().coerceIn(-12.0, 12.0))
        }
    }
    return result
}
