package app.podium

import android.app.Activity
import android.net.Uri
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.asImageBitmap
import app.podium.core.designsystem.artwork.ArtworkLoader
import app.podium.core.lyrics.LrcParser
import app.podium.core.lyrics.Lyrics
import app.podium.core.lyrics.LyricsAttribution
import app.podium.core.lyrics.LyricsRequest
import app.podium.core.lyrics.LyricsResult
import app.podium.core.model.ArtworkRef
import app.podium.core.model.PlaylistCovers
import app.podium.core.model.SourceId
import app.podium.core.model.Track
import app.podium.core.model.TrackId
import app.podium.feature.nowplaying.LyricsGateway
import app.podium.feature.settings.OnlineServiceSettings
import app.podium.feature.settings.OnlineServiceState
import app.podium.feature.settings.ServiceAccount
import app.podium.opus.OpusFavorites
import app.podium.opus.OpusFolders
import app.podium.opus.OpusLocal
import app.podium.opus.OpusLocalLibrary
import app.podium.opus.OpusOnline
import app.podium.opus.OpusPlaylists
import app.podium.opus.OpusTrackIndex
import app.podium.opus.OpusVintagePlayback
import app.podium.opus.OpusVintageSettings
import app.podium.opus.OpusCatalogueSource
import app.podium.player.api.AudioPulse
import app.podium.player.api.SleepTimer
import app.podium.player.api.SleepTimerState
import app.podium.player.service.AudioOutputMonitor
import app.podium.player.service.SystemVolumeController
import app.podium.sources.api.ArtistSummary
import app.podium.sources.api.MusicEnvironment
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import com.mochyy.mochymusic.db.MusicDatabase
import com.mochyy.mochymusic.db.entities.LyricsEntity
import com.mochyy.mochymusic.di.LyricsHelperEntryPoint
import com.mochyy.mochymusic.eq.audio.AudioTap
import com.mochyy.mochymusic.eq.audio.SpectrumAnalyzer
import com.mochyy.mochymusic.models.toMediaMetadata
import com.mochyy.mochymusic.playback.PlayerConnection
import com.mochyy.mochymusic.playback.queues.YouTubeQueue
import com.mochyy.mochymusic.ui.screens.settings.importsync.ImportProvidersRoute
import com.mochyy.mochymusic.ui.screens.settings.importsync.YouTubeSyncRoute
import com.mochyy.mochymusic.utils.OfflineMode
import com.mochyy.mochymusic.utils.SyncUtils
import dagger.hilt.android.EntryPointAccessors
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.datastore.preferences.core.edit
import com.mochyy.mochymusic.constants.OfflineModeKey
import com.mochyy.mochymusic.utils.dataStore
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.pow
import kotlin.math.roundToInt

internal class AppGraph(
    val context: Activity,
    val appScope: CoroutineScope,
    private val database: MusicDatabase,
    private val connection: PlayerConnection,
    sync: SyncUtils,
    initialBoot: Boolean = true,
    private val openOpus: (String) -> Unit,
) : AutoCloseable {
    val catalog = OpusTrackIndex()
    val deviceSettings = OpusVintageSettings(context, connection, appScope)
    val collectionShuffle = CollectionShufflePreferences(context)
    val musicFolders = OpusFolders(context, database, appScope)
    val library = OpusLocalLibrary(database, appScope, catalog, musicFolders)
    val playlists = OpusPlaylists(database, appScope, catalog)
    val favorites = OpusFavorites(database, appScope, catalog, connection, sync)
    val online = OpusOnline(context, database, appScope, catalog, playlists, favorites)
    val collectionProvider = "opus"
    val unifiedFavorites = favoriteCollections(
        online.accountKey, library.songs, favorites.favorites, { online.likedTracks },
        { it.sourceId == OpusLocal },
    ).stateIn<FavoriteCollection?>(appScope, SharingStarted.WhileSubscribed(5_000), null)
    val environments = OpusEnvironments()
    val playbackController = OpusVintagePlayback(connection, catalog, appScope)
    val volume = SystemVolumeController(context)
    val audioOutput = AudioOutputMonitor(context, connection.service, volume, appScope)
    val displayImages = DisplayImages(context, appScope)
    val battery = BatteryMonitor.levels(context).stateIn(appScope, SharingStarted.WhileSubscribed(5_000), null)
    val sounds = DeviceSounds(context, prepareStartup = initialBoot)
    val power = MutableStateFlow(if (initialBoot) Power.BOOTING else Power.ON)
    val stickers by lazy { StickerStoreOwner.store(context) }
    private val cutterDelegate = lazy { app.podium.stickers.SubjectCutter(context) }
    val cutter by cutterDelegate
    val guide by lazy { app.podium.guide.GuideStore(context) }
    val songPages = OpusSongPages(catalog, database)
    val audioPulse: AudioPulse = OpusAudioPulse(connection)
    val sleepTimer: SleepTimer = OpusSleepTimer(connection.service.sleepTimer, appScope)

    val artworkLoader = opusArtworkLoader(context)

    val onlineService = object : OnlineServiceSettings {
        private val offline = context.dataStore.data.map { it[OfflineModeKey] ?: false }.distinctUntilChanged()
        override val state = combine(online.account, offline) { account, offlineMode ->
            OnlineServiceState(
                name = "YouTube Music",
                enabled = !offlineMode,
                basisNote = null,
                account = if (account.signedIn) ServiceAccount.SignedIn(account.name.orEmpty()) else ServiceAccount.SignedOut,
                app = null,
                stayInPodium = true,
            )
        }.stateIn<OnlineServiceState?>(appScope, SharingStarted.Eagerly, null)

        override fun signIn() = openOpus(YouTubeSyncRoute)
        override fun signOut() = openOpus(YouTubeSyncRoute)
        override fun setEnabled(enabled: Boolean) {
            appScope.launch { context.dataStore.edit { it[OfflineModeKey] = !enabled } }
        }
        override fun installApp() = openOpus(YouTubeSyncRoute)
        override fun openApp() = openOpus(YouTubeSyncRoute)
        override fun allowControl() = openOpus(YouTubeSyncRoute)
        override fun openAppInfo() = openOpus(YouTubeSyncRoute)
        override fun setStayInPodium(enabled: Boolean) = openOpus(YouTubeSyncRoute)
    }

    val lyricsOffsetMs = connection.lyricsOffsetMs

    val lyricsGateway = object : LyricsGateway {
        override val attribution = LyricsAttribution("Opus", "https://github.com/josiasromero030-a11y/OPUS")
        private val helper by lazy {
            EntryPointAccessors.fromApplication(context.applicationContext, LyricsHelperEntryPoint::class.java).lyricsHelper()
        }
        override fun allow() = deviceSettings.setOnlineLyrics(true)

        override suspend fun lyrics(request: LyricsRequest): LyricsResult {
            val id = TrackId(request.key)
            val metadata = catalog.metadata(id) ?: connection.mediaMetadata.value?.takeIf { it.id == id.providerKey }
                ?: withContext(Dispatchers.IO) { database.getSongById(id.providerKey)?.toMediaMetadata() }
                ?: return LyricsResult.NotFound
            val saved = withContext(Dispatchers.IO) { database.lyrics(metadata.id).first() }
            val embedded = metadata.localUri?.let { uri ->
                withContext(Dispatchers.IO) { com.mochyy.mochymusic.lyrics.readEmbeddedLyrics(context, Uri.parse(uri)) }
            }
            val result = when {
                saved != null && saved.lyrics != LyricsEntity.LYRICS_NOT_FOUND -> saved.lyrics to saved.provider.orEmpty()
                embedded != null -> embedded to "Embedded"
                deviceSettings.onlineLyrics.value -> helper.getLyrics(metadata).let { it.lyrics to it.provider }
                else -> return LyricsResult.NeedsConsent
            }
            val raw = result.first
            if (raw.isBlank() || raw == LyricsEntity.LYRICS_NOT_FOUND) {
                return if (OfflineMode.isOn) LyricsResult.Offline else LyricsResult.NotFound
            }
            val lyrics = withContext(Dispatchers.Default) {
                LrcParser.synced(raw) ?: LrcParser.plain(raw)
            } ?: return LyricsResult.NotFound
            return LyricsResult.Found(lyrics, attribution.copy(name = result.second.ifBlank { attribution.name }))
        }
    }

    fun openImport() = openOpus(ImportProvidersRoute)
    fun openModules() = openOpus("modules")
    fun startRadio(track: Track) {
        if (track.id.sourceId == OpusCatalogueSource) playbackController.startRadio(track.id.providerKey)
        else playbackController.playContext(listOf(track.id), 0, track.title)
    }

    fun startArtistRadio(artist: ArtistSummary) {
        appScope.launch {
            val endpoint = com.music.innertube.YouTube.artist(artist.id.value.substringAfter('|')).getOrNull()?.artist?.radioEndpoint
            if (endpoint != null) connection.playQueue(YouTubeQueue(endpoint))
        }
    }

    fun vintageRecentTracks(): StateFlow<List<Track>> = database.recentEvents(80).map { events ->
        events.map { catalog.remember(it.song.toMediaMetadata()) }.filter { it.id.sourceId == OpusLocal }.distinctBy { it.id }
    }.stateIn(appScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun togglePower() {
        when (power.value) {
            Power.OFF -> power.value = Power.ON
            Power.BOOTING, Power.ON -> {
                playbackController.pause()
                power.value = Power.OFF
            }
        }
    }

    fun wake() {
        if (power.value == Power.OFF) power.value = Power.ON
    }

    init {
        if (initialBoot) appScope.launch {
            combine(connection.isEffectivelyPlaying, connection.effectivePlaybackState) { _, _ ->
                connection.blocksVintageBoot()
            }.collect { active ->
                if (active) {
                    sounds.cancelStartup()
                    onBootFinished()
                }
            }
        }
    }

    suspend fun prepareBootChime(): Boolean =
        deviceSettings.startupSound.value && !connection.blocksVintageBoot() && sounds.prepareChord()

    fun onBootChime() {
        if (connection.blocksVintageBoot()) {
            sounds.cancelStartup()
            onBootFinished()
        } else if (deviceSettings.startupSound.value) {
            sounds.playChord()
        }
    }

    fun onBootFinished() {
        if (power.value == Power.BOOTING) power.value = Power.ON
    }

    override fun close() {
        if (cutterDelegate.isInitialized()) cutter.close()
        sounds.close()
        volume.close()
    }
}

internal enum class Power { OFF, BOOTING, ON }

private object StickerStoreOwner {
    fun store(context: Activity) = app.podium.stickers.StickerStore(File(context.filesDir, "opus-vintage-stickers"), assets = context.assets)
}

internal class OpusEnvironments {
    fun of(source: SourceId): MusicEnvironment? = when (source) {
        OpusLocal -> MusicEnvironment.LOCAL
        OpusCatalogueSource -> MusicEnvironment.ONLINE
        else -> null
    }
    fun isOnline(id: TrackId) = of(id.sourceId) == MusicEnvironment.ONLINE
}

internal class OpusSongPages(private val catalog: OpusTrackIndex, private val database: MusicDatabase) {
    suspend fun of(id: TrackId): Track? = catalog.cached(id)
        ?: withContext(Dispatchers.IO) { database.getSongById(id.providerKey)?.toMediaMetadata()?.let(catalog::remember) }
}

private class OpusAudioPulse(private val connection: PlayerConnection) : AudioPulse {
    private val frequencies = responseFrequencies()
    private val analyzer = SpectrumAnalyzer(frequencies, smooth = false)
    private val scratch = FloatArray(AudioPulse.SPECTRUM_BANDS)
    private var nextAnalysis = 0L
    private var available = false
    private var lastPosition = -1L
    private var lastTrack: String? = null
    private var ignoreUntil = 0L

    override fun listen(): AutoCloseable {
        AudioTap.listen()
        return AutoCloseable { AudioTap.stopListening() }
    }

    override fun listenSpectrum() = app.podium.player.service.VintageSpectrumListeners.listen()

    override fun spectrumContinuity(): Any? = connection.service.spectrumOf(connection.player)?.vintage?.continuity

    override fun spectrumAt(positionMs: Long, out: FloatArray): Boolean {
        if (!connection.isEffectivelyPlayingNow || connection.service.castConnectionHandler?.isCasting?.value == true) return false
        return connection.service.spectrumOf(connection.player)?.vintage?.read(positionMs, out) == true
    }

    private fun lyricSpectrumAt(positionMs: Long, out: FloatArray): Boolean {
        val now = System.nanoTime()
        if (!connection.isEffectivelyPlayingNow || connection.service.castConnectionHandler?.isCasting?.value == true) {
            available = false
            lastPosition = -1L
            analyzer.reset()
            return false
        }
        val track = connection.mediaMetadata.value?.id
        if (track != lastTrack || (lastPosition >= 0 && (positionMs < lastPosition - 40 || positionMs > lastPosition + 500))) {
            analyzer.reset()
            scratch.fill(0f)
            available = false
            ignoreUntil = now + 250_000_000L
        }
        lastTrack = track
        lastPosition = positionMs
        if (now < ignoreUntil) return false
        if (now >= nextAnalysis) {
            nextAnalysis = now + 32_000_000L
            available = analyzer.update()
            if (available) for (i in scratch.indices) {
                scratch[i] = 10f.pow(analyzer.levels[i] / 20f).coerceIn(0f, 1f)
            }
        }
        if (available && out !== scratch) scratch.copyInto(out, endIndex = minOf(scratch.size, out.size))
        return available
    }

    override fun bassAt(positionMs: Long): Float {
        if (!lyricSpectrumAt(positionMs, scratch)) return -1f
        var low = 0f
        for (i in 0..4) low += scratch[i]
        return low / 5f
    }

    private fun responseFrequencies() =
        com.mochyy.mochymusic.eq.audio.ResponseCurve.logSpaced(AudioPulse.SPECTRUM_BANDS, 32.0, 16_000.0)
}

private class OpusSleepTimer(
    private val timer: com.mochyy.mochymusic.playback.SleepTimer,
    scope: CoroutineScope,
) : SleepTimer {
    override val supportsEndOfAlbum: Boolean = false
    override val state = snapshotFlow<SleepTimerState> {
        when {
            timer.pauseWhenSongEnd -> SleepTimerState.EndOfSong
            timer.isActive -> SleepTimerState.Counting(timer.triggerTime, (timer.totalDurationMillis / 60_000.0).roundToInt())
            else -> SleepTimerState.Off
        }
    }.stateIn(scope, SharingStarted.Eagerly, SleepTimerState.Off)
    override fun start(minutes: Int) = timer.start(minutes)
    override fun stopAtEndOfSong() = timer.start(-1)
    override fun cancel() = timer.clear()
    override fun remainingMs(): Long? = when {
        timer.isPaused -> timer.remainingMillisWhenPaused
        timer.isRunning -> (timer.triggerTime - System.currentTimeMillis()).coerceAtLeast(0)
        else -> null
    }
}

internal fun opusArtworkLoader(context: android.content.Context) = ArtworkLoader { uri, size ->
    val data = PlaylistCovers.assetPath(uri)?.let { "file:///android_asset/$it" }
        ?: ArtworkRef.parse(uri)?.key ?: uri
    val request = ImageRequest.Builder(context).data(data).size(size).allowHardware(false).build()
    context.imageLoader.execute(request).image?.toBitmap()?.asImageBitmap()
}
