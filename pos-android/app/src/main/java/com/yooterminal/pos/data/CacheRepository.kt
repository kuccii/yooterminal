package com.yooterminal.pos.data

/**
 * Reads and writes cached HTTP response bodies so screens keep working without signal.
 *
 * Every call swallows DAO exceptions and degrades to "no cache" rather than crashing a
 * screen, so a corrupted cache is a blank offline view, never a force-close. The clock is
 * injectable so tests can pin [CachedBody.fetchedAt].
 */
class CacheRepository(
    private val dao: CacheDao,
    private val clock: () -> Long = System::currentTimeMillis,
) {

    /** The cached body for [key], or null when it was never written or the cache is broken. */
    suspend fun read(key: String): CachedBody? = try {
        dao.read(key)?.let { CachedBody(body = it.body, fetchedAt = it.fetchedAt) }
    } catch (e: Exception) {
        null
    }

    /** Stores [body] under [key], replacing any previous value for that key. */
    suspend fun write(key: String, body: String) {
        try {
            dao.write(CacheEntry(key = key, body = body, fetchedAt = clock()))
        } catch (e: Exception) {
            // A write that fails must not take a screen down; the next read just misses.
        }
    }

    /** Drops every cached body, e.g. on sign-out. */
    suspend fun clear() {
        try {
            dao.clear()
        } catch (e: Exception) {
            // Best effort only.
        }
    }
}

/** A cached response body and the device time it was fetched. */
data class CachedBody(val body: String, val fetchedAt: Long)

/**
 * Builds the storage key for a request so the same request always reads the same entry.
 *
 * The path is lowercased (routes are case-insensitive) and query parameters are sorted,
 * so `?limit=20&page=1` and `?page=1&limit=20` hit the same slot.
 */
object CacheKey {

    fun of(path: String, query: String = ""): String {
        val normalizedPath = path.lowercase()
        if (query.isBlank()) return normalizedPath
        val sortedQuery = query.split("&").filter { it.isNotBlank() }.sorted().joinToString("&")
        return if (sortedQuery.isEmpty()) normalizedPath else "$normalizedPath?$sortedQuery"
    }
}
