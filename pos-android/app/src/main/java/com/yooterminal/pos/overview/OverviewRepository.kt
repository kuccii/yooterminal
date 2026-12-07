package com.yooterminal.pos.overview

import com.yooterminal.pos.data.AggregateRequest
import com.yooterminal.pos.data.CacheKey
import com.yooterminal.pos.data.CacheRepository
import com.yooterminal.pos.data.EntityQuery
import com.yooterminal.pos.data.EntitySource
import com.yooterminal.pos.data.Json
import java.time.LocalDate
import java.time.YearMonth

/**
 * Metrics for the overview dashboard.
 *
 * Aggregates bookings and schedules for a given month.
 */
data class OverviewMetrics(
    val revenue: Double,
    val ticketsSold: Int,
    val passengersCount: Int,
    val activeSchedulesToday: Int,
    val currency: String,
)

/**
 * Result of loading overview data.
 *
 * When online, uses fresh API data; when offline, falls back to cache or fails.
 */
sealed interface LoadResult {
    data class Fresh(val metrics: OverviewMetrics) : LoadResult
    data class Cached(val metrics: OverviewMetrics, val fetchedAt: Long) : LoadResult
    data object Failed : LoadResult
}

/**
 * Represents the month window for aggregation (first day to last day).
 */
data class MonthWindow(val startDate: String, val endDate: String) {
    companion object {
        /** Creates a window for the month containing the given date. */
        fun forDate(date: String): MonthWindow {
            val parsed = LocalDate.parse(date)
            val yearMonth = YearMonth.from(parsed)
            return MonthWindow(
                startDate = yearMonth.atDay(1).toString(),
                endDate = yearMonth.atEndOfMonth().toString(),
            )
        }
    }
}

/**
 * Loads overview metrics for the dashboard.
 *
 * Aggregates bookings for the month and counts active schedules for today.
 * Can operate online (fetch from API) or offline (from cache).
 */
class OverviewRepository(
    private val source: EntitySource,
    private val cache: CacheRepository,
) {

    /**
     * Loads overview metrics.
     *
     * @param operatorSlug The operator's slug for filtering.
     * @param today Today's date as a string (YYYY-MM-DD), typically from server context.
     * @param currency The operator's currency (UGX, RWF, etc.).
     * @param online Whether to attempt online fetch first.
     * @return LoadResult with metrics or failure status.
     */
    suspend fun load(
        operatorSlug: String,
        today: String,
        currency: String,
        online: Boolean,
    ): LoadResult {
        if (online) {
            val window = MonthWindow.forDate(today)
            try {
                val metrics = fetchMetrics(operatorSlug, window, today, currency)
                // Cache an explicit map (not the data class) so the offline path can
                // decode it without relying on Moshi reflection for Kotlin types.
                cache.write(
                    CacheKey.of("/api/pos/overview", "operator=$operatorSlug&date=$today"),
                    Json.encode(
                        mapOf(
                            "metrics" to mapOf(
                                "revenue" to metrics.revenue,
                                "ticketsSold" to metrics.ticketsSold,
                                "passengersCount" to metrics.passengersCount,
                                "activeSchedulesToday" to metrics.activeSchedulesToday,
                                "currency" to metrics.currency,
                            ),
                            "fetchedAt" to System.currentTimeMillis(),
                        ),
                    ),
                )
                return LoadResult.Fresh(metrics)
            } catch (e: Exception) {
                // Fall through to cache check
            }
        }

        // Try to read from cache
        val cachedBody = cache.read(CacheKey.of("/api/pos/overview", "operator=$operatorSlug&date=$today"))
        if (cachedBody != null) {
            val cachedMetrics = parseCachedMetrics(cachedBody.body, currency)
            return LoadResult.Cached(cachedMetrics, cachedBody.fetchedAt)
        }

        return LoadResult.Failed
    }

    private suspend fun fetchMetrics(
        operatorSlug: String,
        window: MonthWindow,
        today: String,
        currency: String,
    ): OverviewMetrics {
        // Build filter for the month (operator + travel_date in month range)
        val filter = buildMap {
            put("operator_slug", operatorSlug)
            put("travel_date", mapOf("\$gte" to window.startDate, "\$lte" to window.endDate))
        }

        // Aggregate bookings: count, sum_amount, sum_passenger_count
        val aggRequest = AggregateRequest(
            query = filter,
            sum = listOf("amount", "passenger_count"),
        )

        val aggResults = source.aggregate("Booking", aggRequest)
        val aggRow = aggResults.firstOrNull() ?: emptyMap()

        val revenue = (aggRow["sum_amount"] as? Number)?.toDouble() ?: 0.0
        val ticketsSold = (aggRow["count"] as? Number)?.toInt() ?: 0
        val passengersCount = (aggRow["sum_passenger_count"] as? Number)?.toInt() ?: 0

        // Count active schedules for today
        val todayFilter = mapOf(
            "operator_slug" to operatorSlug,
            "travel_date" to today,
            "status" to mapOf("\$ne" to "cancelled"),
        )
        val schedules = source.list("Schedule", EntityQuery(filter = todayFilter))
        val activeSchedules = schedules.size

        return OverviewMetrics(
            revenue = revenue,
            ticketsSold = ticketsSold,
            passengersCount = passengersCount,
            activeSchedulesToday = activeSchedules,
            currency = currency,
        )
    }

    @Suppress("UNCHECKED_CAST")
    private fun parseCachedMetrics(body: String, defaultCurrency: String): OverviewMetrics {
        // Simplified parsing - in production would use Json adapter properly
        return try {
            val rowType = com.squareup.moshi.Types.newParameterizedType(
                Map::class.java, String::class.java, Any::class.java
            )
            val json = Json.moshi.adapter<Map<String, Any>>(rowType).fromJson(body) ?: emptyMap()
            val metrics = json["metrics"] as? Map<String, Any?> ?: emptyMap()
            OverviewMetrics(
                revenue = (metrics["revenue"] as? Number)?.toDouble() ?: 0.0,
                ticketsSold = (metrics["ticketsSold"] as? Number)?.toInt() ?: 0,
                passengersCount = (metrics["passengersCount"] as? Number)?.toInt() ?: 0,
                activeSchedulesToday = (metrics["activeSchedulesToday"] as? Number)?.toInt() ?: 0,
                currency = metrics["currency"] as? String ?: defaultCurrency,
            )
        } catch (e: Exception) {
            OverviewMetrics(0.0, 0, 0, 0, defaultCurrency)
        }
    }
}