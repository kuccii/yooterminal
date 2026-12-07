package com.yooterminal.pos.data

import com.squareup.moshi.JsonClass

/**
 * Server context returned by `GET /api/pos/context`.
 *
 * Contains the operator this device belongs to, the current server time,
 * and app policy (min version, latest version).
 */
@JsonClass(generateAdapter = true)
data class ServerContext(
    val operator: OperatorInfo? = null,
    val user: UserInfo? = null,
    @com.squareup.moshi.Json(name = "server_time") val serverTime: String? = null,
    val app: AppPolicy? = null,
) {
    /** The currency for this operator, defaulting to UGX if operator is missing. */
    val currency: String get() = operator?.currency ?: "UGX"

    /** Today's date as parsed from server_time, in the local timezone. */
    val today: String
        get() {
            if (serverTime == null) return ""
            // Parse ISO string and get date in local timezone
            val instant = java.time.Instant.parse(serverTime)
            val zoned = instant.atZone(java.time.ZoneId.systemDefault())
            return zoned.toLocalDate().toString()
        }

    val todayParsed: java.time.LocalDate
        get() = java.time.LocalDate.parse(today)
}

@JsonClass(generateAdapter = true)
data class OperatorInfo(
    val id: String? = null,
    val name: String? = null,
    val slug: String? = null,
    val country: String? = null,
    val status: String? = null,
    val currency: String? = null,
)

@JsonClass(generateAdapter = true)
data class UserInfo(
    val id: String? = null,
    val email: String? = null,
    val role: String? = null,
)

@JsonClass(generateAdapter = true)
data class AppPolicy(
    @com.squareup.moshi.Json(name = "min_version") val minVersion: String? = null,
    @com.squareup.moshi.Json(name = "latest_version") val latestVersion: String? = null,
    @com.squareup.moshi.Json(name = "apk_url") val apkUrl: String? = null,
    val sha256: String? = null,
)

/**
 * Fetches the POS context from the server.
 *
 * Reads `GET /api/pos/context` and returns the server context with
 * operator info, server time, and app policy.
 */
class ContextRepository(private val client: ApiClient) {

    private companion object {
        private const val CONTEXT_PATH = "/api/pos/context"
    }

    suspend fun loadContext(): ServerContext {
        val body = client.get(CONTEXT_PATH)
        return Json.moshi.adapter(ServerContext::class.java).fromJson(body) ?: ServerContext()
    }
}