package app.podium.opus

import app.podium.opus.CatalogueCache
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogueCacheTest {
    @Test
    fun concurrentRequestsShareTheSameResponse() = runBlocking {
        val cache = CatalogueCache<String, String>(2, 100) { 0 }
        val loadStarted = CompletableDeferred<Unit>()
        val releaseLoad = CompletableDeferred<Unit>()
        val first = async {
            cache.get("profile:home") {
                loadStarted.complete(Unit)
                releaseLoad.await()
                "first page"
            }
        }
        loadStarted.await()
        val second = async { cache.get("profile:home") { error("duplicate request") } }
        releaseLoad.complete(Unit)

        assertEquals("first page", first.await())
        assertEquals("first page", second.await())
    }

    @Test
    fun keysExpireIndependentlyAndFailuresCanBeRetried() = runBlocking {
        var now = 0L
        val cache = CatalogueCache<String, String>(2, 100) { now }
        assertEquals("public", cache.get("public") { "public" })
        assertEquals("private", cache.get("private") { "private" })
        now = 100
        assertTrue(runCatching { cache.get("public") { error("temporary failure") } }.isFailure)
        assertEquals("updated", cache.get("public") { "updated" })
        assertEquals("new private", cache.get("private") { "new private" })
    }
}
