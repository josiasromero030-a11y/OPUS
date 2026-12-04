package app.podium

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.podium.core.model.AlbumIdentityTrace
import app.podium.core.model.AlbumId
import app.podium.core.model.PlaylistId
import app.podium.core.model.Track
import app.podium.player.api.CollectionControls
import app.podium.player.api.CollectionPlaybackId
import app.podium.player.api.CollectionShuffleStore
import app.podium.player.api.CollectionTransport
import app.podium.player.api.PlaybackController
import app.podium.player.api.transportFor
import app.podium.sources.api.RemoteContext
import java.security.MessageDigest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Expose an opaque token to the media session. Raw account scopes remain in the account store. */
internal fun collectionPlaybackId(kind: String, vararg scope: String): CollectionPlaybackId {
    val encoded = CollectionPlaybackId.of(kind, *scope)
    val digest = MessageDigest.getInstance("SHA-256").digest(encoded.value.toByteArray(Charsets.UTF_8))
    return CollectionPlaybackId(digest.toHexString())
}

internal class CollectionShufflePreferences(private val preferences: SharedPreferences) : CollectionShuffleStore {
    constructor(context: Context) : this(context.getSharedPreferences("collection_shuffle", Context.MODE_PRIVATE))

    private val _selected = MutableStateFlow(preferences.all.filter { (key, value) ->
        value == true && !key.startsWith("seed:")
    }.keys.toSet())
    val selected = _selected.asStateFlow()

    override fun enabled(id: CollectionPlaybackId): Boolean = id.value in selected.value

    @Synchronized override fun set(id: CollectionPlaybackId, enabled: Boolean) {
        if (enabled(id) == enabled) return
        val editor = preferences.edit()
        if (enabled) editor.putBoolean(id.value, true) else editor.remove(id.value)
        editor.apply()
        _selected.value = if (enabled) selected.value + id.value else selected.value - id.value
    }

    /** Import once, keeping an enabled choice from either historical Favorites collection. */
    @Synchronized fun seed(id: CollectionPlaybackId, previous: Set<CollectionPlaybackId>) {
        val migrated = "seed:${id.value}"
        if (preferences.contains(migrated)) return
        if (previous.any(::enabled)) set(id, true)
        preferences.edit().putBoolean(migrated, true).apply()
    }
}

@Composable
internal fun collectionControls(
    graph: AppGraph,
    navigator: Navigator,
    id: CollectionPlaybackId,
    origin: RemoteContext? = null,
    historyKey: String? = null,
    controller: PlaybackController = graph.playbackController,
    previousIds: Set<CollectionPlaybackId> = emptySet(),
): CollectionControls {
    val store = graph.collectionShuffle
    val snapshot by controller.snapshot.collectAsStateWithLifecycle()
    val selected by store.selected.collectAsStateWithLifecycle()
    val visibleId = snapshot.collectionId?.takeIf { it in previousIds } ?: id

    fun start(tracks: List<Track>, requested: Int?, label: String) {
        if (tracks.isEmpty()) return
        val shuffle = store.enabled(id) && (tracks.isNotEmpty())
        val index = requested ?: if (shuffle) tracks.indices.random() else 0
        val track = tracks.getOrNull(index) ?: return
        AlbumIdentityTrace.track(track, "selection") {
            mapOf("start_index" to index, "queue_size" to tracks.size, "shuffle" to shuffle,
                "requested_slot" to requested, "mode" to "vintage")
        }
        graph.catalog.remember(tracks)
        controller.playIdentifiedCollection(tracks.map { it.id }, index, label, id, shuffle, origin)
        navigator.showNowPlaying()
    }

    return CollectionControls(
        playing = snapshot.transportFor(visibleId) == CollectionTransport.PAUSE,
        shuffled = visibleId.value in selected,
        playOrPause = { tracks, label ->
            val current = controller.snapshot.value
            val activeId = current.collectionId?.takeIf { it in previousIds } ?: id
            if (tracks.isNotEmpty()) when (current.transportFor(activeId)) {
                CollectionTransport.START -> start(tracks, null, label)
                CollectionTransport.RESUME -> controller.setCollectionPlaying(activeId, true)
                CollectionTransport.PAUSE -> controller.setCollectionPlaying(activeId, false)
            }
        },
        selectTrack = { tracks, index, label -> start(tracks, index, label) },
        toggleShuffle = {
            val active = controller.snapshot.value.collectionId
            val selectedId = active?.takeIf { it in previousIds } ?: id
            val value = !store.enabled(selectedId)
            store.set(id, value)
            if (selectedId != id) store.set(selectedId, value)
            if (active == selectedId) controller.syncCollectionShuffle(selectedId)
        },
    )
}

internal fun localPlaylistId(id: String) = collectionPlaybackId("local-playlist", id)
internal fun localAlbumId(id: AlbumId) = collectionPlaybackId("local-album", id.value)
internal val localFavoritesId = collectionPlaybackId("local-favorites")
internal fun onlineFavoritesId(source: String, account: String) = collectionPlaybackId("online-favorites", source, account)
internal fun unifiedFavoritesId(source: String, account: String) = collectionPlaybackId("favorites", source, account)
internal fun onlineSavedPlaylistId(source: String, account: String, id: String) =
    collectionPlaybackId("online-saved-playlist", source, account, id)
internal fun onlineCollectionId(id: PlaylistId, isAlbum: Boolean, account: String) =
    collectionPlaybackId(if (isAlbum) "online-album" else "online-playlist", id.value, account)
