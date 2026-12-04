package app.podium.opus

import androidx.datastore.preferences.core.preferencesOf
import app.podium.player.api.EqualizerMode
import app.podium.player.api.EqualizerPreset
import com.mochyy.mochymusic.constants.CrossfadeDurationKey
import com.mochyy.mochymusic.constants.CrossfadeEnabledKey
import com.mochyy.mochymusic.constants.CrossmixMode
import com.mochyy.mochymusic.constants.CrossmixModeKey
import com.mochyy.mochymusic.eq.EqSettings
import com.mochyy.mochymusic.eq.data.FilterType
import com.mochyy.mochymusic.eq.data.ParametricEQBand
import com.mochyy.mochymusic.models.MediaMetadata
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VintageAdaptersTest {
    @Test fun transitionReadsTheEffectiveOpusMode() {
        assertEquals("Crossmix", vintageTransition(preferencesOf()).description)
        val legacy = preferencesOf(CrossfadeEnabledKey to true, CrossfadeDurationKey to 6f)
        assertEquals(6f, vintageTransition(legacy).seconds)
        val automatic = preferencesOf(CrossmixModeKey to CrossmixMode.AUTO_CROSSFADE.name, CrossfadeDurationKey to 12f)
        assertEquals(5f, vintageTransition(automatic).seconds)
        val off = preferencesOf(CrossmixModeKey to CrossmixMode.OFF.name, CrossfadeEnabledKey to true)
        assertEquals(0f, vintageTransition(off).seconds)
    }

    @Test fun vintageEqReadsTheEnabledStateAndExactOriginalBandGains() {
        val mode = EqualizerMode.BASIC
        val gains = EqualizerPreset.BASS.gainsFor(mode)
        val nodes = mode.frequenciesHz.zip(gains).map { (hz, db) -> ParametricEQBand(hz.toDouble(), db.toDouble()) }
        val eq = EqSettings(enabled = true, nodes = nodes)
        val reading = readEqualizer(eq, mode)
        assertTrue(reading.enabled)
        assertEquals(EqualizerPreset.BASS, reading.preset)
        assertEquals(gains, reading.gainsDb)
        assertFalse(readEqualizer(eq.copy(enabled = false), mode).enabled)
    }

    @Test fun customBandEditPreservesOtherOpusFilters() {
        val shelf = ParametricEQBand(120.0, 3.0, filterType = FilterType.LSC)
        val other = ParametricEQBand(2500.0, -2.0, q = 0.8)
        val original = readEqualizer(EqSettings(enabled = true, nodes = listOf(shelf, other)), EqualizerMode.BASIC)
        val changed = original.withGain(1, original.gainsDb[1] + 2f)
        val result = editedVintageBands(listOf(shelf, other), original, changed)
        assertEquals(listOf(shelf, other), result.take(2))
        assertEquals(1000.0, result.last().frequency, 0.0)
        assertEquals(2.0, result.last().gain, 0.001)
    }

    @Test fun nativeTrackIdentityAndDurationAreRetained() {
        val metadata = MediaMetadata("a", "Title", listOf(MediaMetadata.Artist("artist", "Name")), 173)
        val online = metadata.toVintageTrack()
        val local = metadata.copy(localUri = "content://media/external/audio/media/a").toVintageTrack()
        assertEquals(OpusCatalogueSource, online.id.sourceId)
        assertEquals(OpusLocal, local.id.sourceId)
        assertEquals("a", local.id.opusId)
        assertEquals(173_000L, online.durationMs)
        assertEquals("artist", online.artists.single().id?.value?.substringAfter('|'))
    }
}
