package app.podium.opus

import androidx.media3.common.Player
import app.podium.core.common.PodiumError
import app.podium.core.model.AlbumId
import app.podium.core.model.AlbumRef
import app.podium.core.model.ArtistCredit
import app.podium.core.model.ArtistId
import app.podium.core.model.ArtworkRef
import app.podium.core.model.Explicitness
import app.podium.core.model.MediaKind
import app.podium.core.model.QueueUid
import app.podium.core.model.SourceId
import app.podium.core.model.SourceRef
import app.podium.core.model.Track
import app.podium.core.model.TrackId
import app.podium.player.api.CollectionPlaybackId
import app.podium.player.api.ControlSet
import app.podium.player.api.NowPlayingItem
import app.podium.player.api.PauseReason
import app.podium.player.api.PlayIntent
import app.podium.player.api.PlaybackController
import app.podium.player.api.PlaybackSnapshot
import app.podium.player.api.PlaybackStatus
import app.podium.player.api.PlaybackOwner
import app.podium.player.api.QueueEntry
import app.podium.player.api.QueueOrigin
import app.podium.player.api.QueueView
import app.podium.player.api.RepeatMode
import app.podium.sources.api.RemoteContext
import com.mochyy.mochymusic.extensions.toMediaItem
import com.mochyy.mochymusic.models.MediaMetadata
import com.mochyy.mochymusic.playback.PlayerConnection
import com.mochyy.mochymusic.playback.queues.ListQueue
import com.mochyy.mochymusic.playback.queues.YouTubeQueue
import com.music.innertube.models.WatchEndpoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

internal val OpusLocal = SourceId("opus-local")
internal val OpusCatalogueSource = SourceId("opus-online")
internal val TrackId.opusId get() = value.substringAfter(TrackId.SEPARATOR)

private fun sourceFor(id: String, local: Boolean = false) =
    if (local || id.startsWith("local:")) OpusLocal else OpusCatalogueSource

internal fun MediaMetadata.toVintageTrack(): Track {
    val source = sourceFor(id, localUri != null)
    return Track(
        id = TrackId.of(source, id),
        source = SourceRef(source, id),
        title = title,
        artists = artists.map { ArtistCredit(it.name, id = it.id?.let { key -> ArtistId.of(source, key) }) },
        album = album?.let { AlbumRef(it.title, AlbumId.of(source, it.id)) },
        durationMs = duration.takeIf { it >= 0 }?.times(1000L),
        artwork = thumbnailUrl?.let { ArtworkRef(source, it) },
        explicitness = if (explicit) Explicitness.EXPLICIT else Explicitness.UNKNOWN,
        kind = if (isVideoSong) MediaKind.MUSIC_VIDEO else MediaKind.SONG,
    )
}

/** Metadata for the UI's source-qualified keys. The authoritative songs stay in OPUS. */
internal class OpusTrackIndex {
    private val tracks = java.util.concurrent.ConcurrentHashMap<TrackId, Track>()
    private val original = java.util.concurrent.ConcurrentHashMap<String, MediaMetadata>()

    fun remember(media: MediaMetadata): Track = media.toVintageTrack().also {
        original[media.id] = media
        tracks[it.id] = it
    }

    fun remember(tracks: List<Track>) {
        tracks.forEach { this.tracks[it.id] = it }
    }

    fun cached(id: TrackId): Track? = tracks[id]
    fun metadata(id: TrackId): MediaMetadata? = original[id.opusId]
    fun key(id: String): TrackId = TrackId.of(sourceFor(id, original[id]?.localUri != null), id)
}

/** Both presentations send their commands through OPUS' active PlayerConnection. */
internal class OpusVintagePlayback(
    private val connection: PlayerConnection,
    private val index: OpusTrackIndex,
    scope: CoroutineScope,
) : PlaybackController {
    private val collection = MutableStateFlow<Pair<String, CollectionPlaybackId>?>(null)

    override val queue = connection.queueSnapshot.map { state ->
        QueueView(
            entries = state.items.mapIndexed { position, entry ->
                QueueEntry(
                    uid = QueueUid(entry.uid.toString()),
                    trackId = index.key(entry.mediaId),
                    title = entry.title,
                    artistDisplay = entry.artist,
                    artworkUri = entry.artworkUri?.toString(),
                    durationMs = entry.duration.takeIf { it > 0 },
                    origin = when {
                        entry.isAutoplay -> QueueOrigin.AUTOPLAY
                        entry.isManual -> QueueOrigin.USER_QUEUED
                        else -> QueueOrigin.CONTEXT
                    },
                    isCurrent = position == state.currentIndex,
                )
            },
            currentIndex = state.currentIndex,
            contextLabel = state.title,
        )
    }.flowOn(Dispatchers.Default).stateIn(scope, SharingStarted.Eagerly, QueueView())

    private val cast = connection.service.castConnectionHandler
    private val casting = cast?.isCasting ?: MutableStateFlow(false)
    override val snapshot = combine(connection.mediaMetadata, connection.uiState.transportState, queue, collection, casting) { metadata, transport, queue, context, remote ->
        val track = metadata?.let(index::remember)
        val current = queue.entries.getOrNull(queue.currentIndex)
        val player = connection.player
        val status = when {
            !remote && player.playerError != null -> PlaybackStatus.Error(PodiumError.Network(player.playerError?.localizedMessage.orEmpty()))
            track == null -> PlaybackStatus.Idle
            remote && cast?.castIsBuffering?.value == true -> PlaybackStatus.Buffering
            remote && cast?.castIsPlaying?.value == true -> PlaybackStatus.Playing
            remote -> PlaybackStatus.Paused(PauseReason.REMOTE)
            transport.playbackState == Player.STATE_ENDED -> PlaybackStatus.Ended
            transport.playbackState == Player.STATE_BUFFERING -> PlaybackStatus.Buffering
            transport.isPlaying -> PlaybackStatus.Playing
            else -> PlaybackStatus.Paused(PauseReason.USER)
        }
        PlaybackSnapshot(
            status = status,
            intent = if (if (remote) cast?.castIsPlaying?.value == true else player.playWhenReady) PlayIntent.PLAY else PlayIntent.PAUSE,
            owner = if (remote) PlaybackOwner.Remote(cast?.castDeviceName?.value ?: "Cast", null) else PlaybackOwner.Podium,
            item = track?.let {
                NowPlayingItem(
                    uid = current?.uid ?: QueueUid(it.id.value),
                    trackId = it.id,
                    title = it.title,
                    artistDisplay = it.artistDisplay,
                    albumTitle = it.album?.title,
                    artworkUri = it.artwork?.key,
                    durationMs = it.durationMs,
                    indexInQueue = queue.currentIndex,
                    queueSize = queue.entries.size,
                    servedByDisplayName = null,
                    resolutionPath = null,
                    kind = it.kind,
                )
            },
            repeatMode = when (transport.repeatMode) {
                Player.REPEAT_MODE_ONE -> RepeatMode.ONE
                Player.REPEAT_MODE_ALL -> RepeatMode.ALL
                else -> RepeatMode.OFF
            },
            shuffleEnabled = transport.shuffleModeEnabled,
            controls = ControlSet(next = transport.canSkipNext, previous = transport.canSkipPrevious),
            collectionId = context?.second?.takeIf { context.first == queue.contextLabel },
        )
    }.stateIn(scope, SharingStarted.Eagerly, PlaybackSnapshot())

    override fun positionMs(): Long = connection.effectivePositionMs
    override fun play() = connection.play()
    override fun pause() = connection.pause()
    override fun togglePlayPause() = connection.togglePlayPause()
    override fun next() = connection.seekToNext()
    override fun previous() = connection.seekToPrevious()
    override fun seekTo(positionMs: Long) = connection.seekTo(positionMs)

    override fun setRepeat(mode: RepeatMode) {
        connection.player.repeatMode = when (mode) {
            RepeatMode.OFF -> Player.REPEAT_MODE_OFF
            RepeatMode.ALL -> Player.REPEAT_MODE_ALL
            RepeatMode.ONE -> Player.REPEAT_MODE_ONE
        }
    }

    override fun setShuffle(enabled: Boolean) {
        connection.player.shuffleModeEnabled = enabled
    }

    override fun playContext(tracks: List<TrackId>, startIndex: Int, contextLabel: String?, shuffle: Boolean, radio: Boolean) {
        collection.value = null
        if (radio) tracks.getOrNull(startIndex)?.let { startRadio(it.opusId) } else playList(tracks, startIndex, contextLabel, shuffle)
    }

    override fun playIdentifiedCollection(
        tracks: List<TrackId>, startIndex: Int, contextLabel: String, collectionId: CollectionPlaybackId,
        shuffle: Boolean, origin: RemoteContext?,
    ) {
        collection.value = contextLabel to collectionId
        playList(tracks, startIndex, contextLabel, shuffle)
    }

    private fun playList(tracks: List<TrackId>, startIndex: Int, label: String?, shuffle: Boolean) {
        if (startIndex !in tracks.indices) return
        val items = tracks.map { id -> index.metadata(id)?.toMediaItem() ?: return }
        connection.playQueue(ListQueue(label, items, startIndex, initialShuffle = shuffle))
    }

    override fun playSearchTrack(track: TrackId, contextLabel: String) =
        if (track.sourceId == OpusCatalogueSource) startRadio(track.opusId) else playContext(listOf(track), 0, contextLabel)

    fun startRadio(mediaId: String) {
        val metadata = index.metadata(index.key(mediaId))
        connection.playQueue(YouTubeQueue(WatchEndpoint(videoId = mediaId), preloadItem = metadata))
    }

    override fun playNext(tracks: List<TrackId>) = connection.playNext(tracks.mapNotNull { index.metadata(it)?.toMediaItem() })
    override fun addToQueue(tracks: List<TrackId>) = connection.addToQueue(tracks.mapNotNull { index.metadata(it)?.toMediaItem() })

    override fun move(uid: QueueUid, toIndex: Int) {
        val moving = uid.value.toIntOrNull() ?: return
        val entries = queue.value.entries.filter { it.uid != uid }
        val predecessor = entries.getOrNull(toIndex - 1)?.uid?.value?.toIntOrNull() ?: return
        connection.moveQueueItem(moving, predecessor)
    }

    override fun remove(uids: Set<QueueUid>) = connection.removeQueueItems(uids.mapNotNull { it.value.toIntOrNull() })
    override fun skipTo(uid: QueueUid) { uid.value.toIntOrNull()?.let(connection::playQueueItem) }
    override fun clearUpcoming() { remove(queue.value.upNext.mapTo(mutableSetOf()) { it.uid }) }
}
