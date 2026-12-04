package app.podium.player.api

enum class QueueOrigin { PLAY_NEXT, USER_QUEUED, CONTEXT, RADIO, AUTOPLAY }

enum class RepeatMode { OFF, ALL, ONE }

/** Split a list into contiguous runs sharing the same key, preserving order. */
fun <T, K> List<T>.runsBy(key: (T) -> K): List<Pair<K, List<T>>> {
    val runs = mutableListOf<Pair<K, MutableList<T>>>()
    for (item in this) {
        val k = key(item)
        if (runs.isNotEmpty() && runs.last().first == k) runs.last().second += item else runs += k to mutableListOf(item)
    }
    return runs
}
