package com.yooterminal.pos.data

import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.Types
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.withContext
import okhttp3.ConnectionSpec
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.TlsVersion
import java.util.concurrent.TimeUnit

/**
 * The one signal a screen needs to leave whatever it is doing and return to
 * sign-in after the session expires, no matter where the 401 came from.
 *
 * A collector attached before the failure always receives it. [notifyExpired]
 * uses `tryEmit` so it never suspends; nothing is replayed to a collector that
 * attaches later, so a stale 401 cannot sign out a fresh session.
 */
object AuthEvents {

    private val _expired = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    val expired: SharedFlow<Unit> = _expired.asSharedFlow()

    fun notifyExpired() {
        _expired.tryEmit(Unit)
    }
}

/**
 * JSON-over-HTTPS client for the operator API.
 *
 * Authenticated calls attach the bearer token from [SessionStore]; a 401 on one
 * of them clears the session and emits [AuthEvents.expired] exactly once before
 * throwing [AuthExpiredException]. Sign-in goes through [postUnauthenticated],
 * which never sends the token: its 401 means bad credentials, not an expired
 * session, so the stored token is left alone.
 *
 * The constructor takes any base URL so tests can point at a local
 * `MockWebServer`; production builds go through [production], which enforces
 * HTTPS before a client exists.
 */
class ApiClient(
    val baseUrl: String,
    private val session: SessionStore,
    private val http: OkHttpClient = defaultHttp(),
) {

    suspend fun get(path: String): String = execute("GET", path, body = null, authenticated = true)

    suspend fun post(path: String, body: String): String =
        execute("POST", path, body, authenticated = true)

    suspend fun patch(path: String, body: String): String =
        execute("PATCH", path, body, authenticated = true)

    suspend fun delete(path: String): String =
        execute("DELETE", path, body = null, authenticated = true)

    /** Sign-in and other flows that must never carry a stored token. */
    suspend fun postUnauthenticated(path: String, body: String): String =
        execute("POST", path, body, authenticated = false)

    private suspend fun execute(
        method: String,
        path: String,
        body: String?,
        authenticated: Boolean,
    ): String = withContext(Dispatchers.IO) {
        val requestBuilder = Request.Builder().url(baseUrl.trimEnd('/') + path)
        if (authenticated) {
            session.token()?.let { requestBuilder.header("Authorization", "Bearer $it") }
        }
        requestBuilder.method(method, body?.toRequestBody(JSON))

        http.newCall(requestBuilder.build()).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (response.isSuccessful) return@use text

            if (response.code == 401) {
                if (authenticated) {
                    session.clear()
                    AuthEvents.notifyExpired()
                    throw AuthExpiredException()
                }
                throw InvalidCredentialsException()
            }
            throw ApiException(errorMessage(text, response.code), response.code)
        }
    }

    /** The server's own wording when it shares any, else a readable fallback. */
    private fun errorMessage(text: String, status: Int): String =
        runCatching {
            val body = errorAdapter.fromJson(text) ?: return@runCatching null
            (body["error"] as? String)?.takeIf { it.isNotBlank() }
                ?: (body["message"] as? String)?.takeIf { it.isNotBlank() }
        }.getOrNull() ?: "Request failed ($status)"

    companion object {

        const val PRODUCTION_BASE_URL = "https://www.yooterminal.com"

        private val JSON = "application/json; charset=utf-8".toMediaType()

        private val errorAdapter: JsonAdapter<Map<String, Any>> = Json.moshi.adapter(
            Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java),
        )

        /** TLS 1.2 only, with timeouts; deliberately no logging interceptor. */
        fun defaultHttp(): OkHttpClient = OkHttpClient.Builder()
            .connectionSpecs(
                listOf(
                    ConnectionSpec.Builder(ConnectionSpec.MODERN_TLS)
                        .tlsVersions(TlsVersion.TLS_1_2)
                        .build(),
                ),
            )
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()

        /** The real app's client: the only door that insists on HTTPS. */
        fun production(
            session: SessionStore,
            http: OkHttpClient = defaultHttp(),
        ): ApiClient {
            requireHttpsBaseUrl(PRODUCTION_BASE_URL)
            return ApiClient(PRODUCTION_BASE_URL, session, http)
        }
    }
}

/** Rejects a non-HTTPS API origin. Called by [ApiClient.production] before any request. */
internal fun requireHttpsBaseUrl(baseUrl: String) {
    require(baseUrl.startsWith("https://")) { "Base URL must use https://" }
}
