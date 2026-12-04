package app.podium.core.model

import java.util.concurrent.atomic.AtomicLong

/** Opt-in probe installed only by the private Android build. Call sites project fields explicitly. */
object AlbumIdentityTrace {
    interface Sink {
        fun active(): Boolean
        fun select(album: String)
        fun selected(): String?
        fun generation(): String?
        fun editionOf(video: String): String?
        fun metadataTag(generation: String, text: String): String? = null
        fun associate(album: String, video: String)
        fun add(generation: String, album: String, operation: Long?, event: String, fields: Map<String, Any?>)
    }

    @Volatile var sink: Sink? = null
    private val sequence = AtomicLong(System.nanoTime().ushr(12))
    private val publicAlbum = Regex("MPRE[A-Za-z0-9_-]{1,96}")
    private val publicPlaylist = Regex("OLAK5uy[A-Za-z0-9_-]{1,96}")
    private val publicVideo = Regex("[A-Za-z0-9_-]{11}")

    fun album(value: String?) = value?.takeIf(publicAlbum::matches)
    fun playlist(value: String?) = value?.removePrefix("VL")?.takeIf(publicPlaylist::matches)
    fun video(value: String?) = value?.takeIf(publicVideo::matches)

    fun select(id: PlaylistId) {
        val target = sink ?: return
        if (id.sourceId.value == "ytmusic") album(id.providerKey)?.let(target::select)
    }

    fun begin(id: String): Run? {
        val target = sink ?: return null
        val edition = album(id) ?: return null
        if (target.selected() != edition) return null
        return target.generation()?.let { Run(target, it, edition, sequence.incrementAndGet()) }
    }

    class Run internal constructor(private val target: Sink, private val generation: String, val album: String,
                                   private val operation: Long) {
        fun event(name: String, vararg fields: Pair<String, Any?>) =
            target.add(generation, album, operation, name, fields.toMap())

        fun metadataTag(text: String): String? = target.metadataTag(generation, text)

        fun associate(id: String?) {
            if (target.generation() == generation) video(id)?.let { target.associate(album, it) }
        }
    }

    /** Resolve an existing track to an edition without inspecting credentials, URLs or providerData. */
    fun track(id: TrackId, edition: AlbumId? = null, name: String, fields: () -> Map<String, Any?> = { emptyMap() }) {
        val target = sink ?: return
        val generation = target.generation() ?: return
        if (id.sourceId.value != "ytmusic") return
        val key = video(id.providerKey) ?: return
        val declared = edition?.takeIf { it.sourceId.value == "ytmusic" }?.value?.substringAfter('|')
        val context = target.editionOf(key) ?: album(declared)?.takeIf { it == target.selected() } ?: return
        target.add(generation, context, null, name, fields() + ("video" to key))
    }

    fun track(track: Track, name: String, fields: () -> Map<String, Any?> = { emptyMap() }) =
        track(track.id, track.album?.id ?: track.artwork?.albumEdition, name, fields)
}
