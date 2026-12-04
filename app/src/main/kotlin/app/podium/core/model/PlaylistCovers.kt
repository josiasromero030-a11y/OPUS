package app.podium.core.model

/** Stable artwork keys for Podium's own playlists. Persist the key, independent of asset URLs. */
object PlaylistCovers {
    const val DEFAULT = "disc_default"
    private const val PREFIX = "podium-playlist-cover://"
    val keys: List<String> = listOf(
        DEFAULT, "disc_2-blue", "disc_3-blue", "disc_4-platinium", "disc_5-redliquid",
        "disc_6-silver", "disc_7-tatto", "disc_8-disco", "disc_9-error", "disc_10-aura",
        "disc_11-fire", "disc_12-minecraft", "disc_13-vicecity", "disc_14-city", "disc_15_common",
        "airpods", "cd", "die", "headphone", "music_curse", "supreme",
    ) + (12..22).map { "cover_$it" }

    fun uri(key: String?): String? = key?.takeIf(keys::contains)?.let { PREFIX + it }

    fun assetPath(uri: String): String? = uri.takeIf { it.startsWith(PREFIX) }
        ?.removePrefix(PREFIX)?.takeIf(keys::contains)?.let { "playlist_covers/$it.jpg" }
}
