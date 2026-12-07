package com.yooterminal.pos.data

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class CacheRepositoryTest {

    /** A DAO that behaves like Room's REPLACE insert without an Android runtime. */
    private class FakeCacheDao : CacheDao {
        val entries = mutableMapOf<String, CacheEntry>()
        override suspend fun read(key: String): CacheEntry? = entries[key]
        override suspend fun write(entry: CacheEntry) {
            entries[entry.key] = entry
        }
        override suspend fun clear() {
            entries.clear()
        }
    }

    @Test
    fun `write then read returns the body and timestamp`() = runBlocking {
        val repo = CacheRepository(FakeCacheDao(), clock = { 1234L })
        val key = CacheKey.of("/api/entities/companies")

        repo.write(key, """{"name":"YooTerminal"}""")
        val cached = repo.read(key)

        assertNotNull(cached)
        assertEquals("""{"name":"YooTerminal"}""", cached?.body)
        assertEquals(1234L, cached?.fetchedAt)
    }

    @Test
    fun `read of an unknown key returns null`() = runBlocking {
        // First launch with no signal: nothing was ever written, so the screen
        // must be told "no offline copy" rather than crash.
        val repo = CacheRepository(FakeCacheDao(), clock = { 1L })
        assertNull(repo.read(CacheKey.of("/api/entities/companies")))
    }

    @Test
    fun `write replaces rather than duplicating`() = runBlocking {
        val dao = FakeCacheDao()
        val repo = CacheRepository(dao, clock = { 1L })
        val key = CacheKey.of("/api/entities/companies")

        repo.write(key, "first")
        repo.write(key, "second")

        assertEquals("second", repo.read(key)?.body)
        assertEquals(1, dao.entries.size)
    }

    @Test
    fun `clear removes every key`() = runBlocking {
        val dao = FakeCacheDao()
        val repo = CacheRepository(dao, clock = { 1L })

        repo.write(CacheKey.of("/a"), "1")
        repo.write(CacheKey.of("/b"), "2")
        repo.clear()

        assertNull(repo.read(CacheKey.of("/a")))
        assertNull(repo.read(CacheKey.of("/b")))
        assertEquals(0, dao.entries.size)
    }

    @Test
    fun `key normalizes path and query deterministically`() {
        val a = CacheKey.of("/API/Entities/Companies", "limit=20&page=1")
        val b = CacheKey.of("/api/entities/companies", "page=1&limit=20")
        assertEquals(a, b)
    }
}
