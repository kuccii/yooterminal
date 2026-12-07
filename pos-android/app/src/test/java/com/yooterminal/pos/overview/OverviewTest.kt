package com.yooterminal.pos.overview

import com.yooterminal.pos.data.AggregateRequest
import com.yooterminal.pos.data.CacheDao
import com.yooterminal.pos.data.CacheEntry
import com.yooterminal.pos.data.CacheKey
import com.yooterminal.pos.data.CacheRepository
import com.yooterminal.pos.data.EntityQuery
import com.yooterminal.pos.data.EntitySource
import com.yooterminal.pos.data.Json
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import okhttp3.mockwebserver.MockWebServer

class OverviewTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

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

    /**
     * An [EntitySource] stub with overridable per-entity responses, so every
     * implementation satisfies the full contract (including `update`).
     */
    private class FakeSource(
        private val bookings: List<Map<String, Any?>> = emptyList(),
        private val schedules: List<Map<String, Any?>> = emptyList(),
    ) : EntitySource {
        override suspend fun list(entity: String, query: EntityQuery): List<Map<String, Any?>> {
            if (entity == "Schedule") return schedules
            if (entity == "Booking") return bookings
            return emptyList()
        }

        override suspend fun aggregate(entity: String, request: AggregateRequest): List<Map<String, Any?>> {
            if (entity == "Booking") return bookings
            return emptyList()
        }

        override suspend fun update(entity: String, id: String, patch: Map<String, Any?>): Map<String, Any?> {
            throw UnsupportedOperationException("not used in overview tests")
        }
    }

    @Test
    fun `month window is the first and last day of the month`() = runBlocking {
        val window = MonthWindow.forDate("2026-11-19")

        assertEquals("2026-11-01", window.startDate)
        assertEquals("2026-11-30", window.endDate)
    }

    @Test
    fun `month window handles a leap-year February`() = runBlocking {
        val window = MonthWindow.forDate("2024-02-15")

        assertEquals("2024-02-01", window.startDate)
        assertEquals("2024-02-29", window.endDate)
    }

    @Test
    fun `online load aggregates bookings for the month and counts active schedules`() = runBlocking {
        val source = FakeSource(
            bookings = listOf(
                mapOf(
                    "count" to 12.0,
                    "sum_amount" to 450000.0,
                    "sum_passenger_count" to 15.0,
                ),
            ),
            schedules = listOf(mapOf("id" to "sch-1"), mapOf("id" to "sch-2")),
        )
        val cache = CacheRepository(FakeCacheDao())
        val repo = OverviewRepository(source, cache)

        val result = repo.load("demo-bus", "2026-11-19", "UGX", online = true)

        val metrics = (result as? LoadResult.Fresh)?.metrics
            ?: error("expected Fresh, got $result")
        assertEquals(450000.0, metrics.revenue, 0.0)
        assertEquals(12, metrics.ticketsSold)
        assertEquals(15, metrics.passengersCount)
        assertEquals(2, metrics.activeSchedulesToday)
        assertEquals("UGX", metrics.currency)
    }

    @Test
    fun `an empty month yields zeros`() = runBlocking {
        val repo = OverviewRepository(FakeSource(), CacheRepository(FakeCacheDao()))

        val result = repo.load("demo-bus", "2026-11-19", "UGX", online = true)

        val metrics = (result as? LoadResult.Fresh)?.metrics
            ?: error("expected Fresh, got $result")
        assertEquals(0.0, metrics.revenue, 0.0)
        assertEquals(0, metrics.ticketsSold)
        assertEquals(0, metrics.passengersCount)
        assertEquals(0, metrics.activeSchedulesToday)
        assertEquals("UGX", metrics.currency)
    }

    @Test
    fun `offline load with no cache returns failed result`() = runBlocking {
        val repo = OverviewRepository(FakeSource(), CacheRepository(FakeCacheDao(), clock = { 1234L }))

        val result = repo.load("demo-bus", "2026-11-19", "UGX", online = false)

        assertEquals(LoadResult.Failed, result)
    }

    @Test
    fun `offline load with a cached body returns the cached metrics`() = runBlocking {
        val fetchedAt = 1234L
        val cachedBody = Json.encode(
            mapOf(
                "metrics" to mapOf(
                    "revenue" to 100000.0,
                    "ticketsSold" to 5,
                    "passengersCount" to 15,
                    "activeSchedulesToday" to 3,
                    "currency" to "UGX",
                ),
                "fetchedAt" to fetchedAt,
            ),
        )
        val dao = FakeCacheDao()
        val cache = CacheRepository(dao, clock = { fetchedAt })
        cache.write(CacheKey.of("/api/pos/overview", "operator=demo-bus&date=2026-11-19"), cachedBody)

        val repo = OverviewRepository(FakeSource(), cache)
        val result = repo.load("demo-bus", "2026-11-19", "UGX", online = false)

        val cached = result as? LoadResult.Cached
            ?: error("expected Cached, got $result")
        assertEquals(100000.0, cached.metrics.revenue, 0.0)
        assertEquals(5, cached.metrics.ticketsSold)
        assertEquals(15, cached.metrics.passengersCount)
        assertEquals(3, cached.metrics.activeSchedulesToday)
        assertEquals("UGX", cached.metrics.currency)
        assertEquals(fetchedAt, cached.fetchedAt)
    }

    @Test
    fun `fresh loads are written to the cache for later offline use`() = runBlocking {
        val dao = FakeCacheDao()
        val source = FakeSource(bookings = listOf(mapOf("count" to 1.0, "sum_amount" to 5000.0, "sum_passenger_count" to 2.0)))
        val cache = CacheRepository(dao, clock = { 777L })
        val repo = OverviewRepository(source, cache)

        repo.load("demo-bus", "2026-11-19", "UGX", online = true)

        val cached = dao.entries.values.firstOrNull()
        assertTrue("cache should hold one entry", cached != null)
        // The body must re-parse to the same metrics through the offline path.
        val reloaded = repo.load("demo-bus", "2026-11-19", "UGX", online = false)
        val cachedMetrics = reloaded as? LoadResult.Cached
            ?: error("expected Cached, got $reloaded")
        assertEquals(5000.0, cachedMetrics.metrics.revenue, 0.0)
        assertEquals(1, cachedMetrics.metrics.ticketsSold)
    }

    @Test
    fun `a malformed cache body degrades to zeros rather than crashing`() = runBlocking {
        val cache = CacheRepository(FakeCacheDao(), clock = { 1L })
        cache.write(CacheKey.of("/api/pos/overview", "operator=demo-bus&date=2026-11-19"), "{not json")

        val repo = OverviewRepository(FakeSource(), cache)
        val result = repo.load("demo-bus", "2026-11-19", "UGX", online = false)

        val cached = result as? LoadResult.Cached
            ?: error("expected Cached, got $result")
        assertEquals(0.0, cached.metrics.revenue, 0.0)
        assertEquals("UGX", cached.metrics.currency)
    }
}
