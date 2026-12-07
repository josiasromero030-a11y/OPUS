package app.podium.opus

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Short-lived catalogue pages. Concurrent callers reuse a successful response. */
internal class CatalogueCache<K, V>(
    private val capacity: Int,
    private val maxAgeMs: Long,
    private val elapsedMs: () -> Long,
) {
    private data class Entry<V>(val loadedAt: Long, val value: V)

    private val mutex = Mutex()
    private val entries = LinkedHashMap<K, Entry<V>>(capacity, .75f, true)

    suspend fun get(key: K, load: suspend () -> V): V = mutex.withLock {
        val previous = entries[key]
        if (previous != null && elapsedMs() - previous.loadedAt < maxAgeMs) {
            return@withLock previous.value
        }
        val value = load()
        entries[key] = Entry(elapsedMs(), value)
        if (entries.size > capacity) entries.remove(entries.keys.first())
        value
    }
}
