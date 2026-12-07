package com.yooterminal.pos.data

import com.squareup.moshi.JsonAdapter
import kotlinx.coroutines.runBlocking
import okhttp3.ConnectionSpec
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import java.time.ZoneId

class ContextRepositoryTest {

    private class FakeCipher : TokenCipher {
        override fun encrypt(plain: String) = "enc:$plain"
        override fun decrypt(blob: String) = blob.removePrefix("enc:").takeIf { blob.startsWith("enc:") }
    }

    private class MemoryStore : KeyValueStore {
        private val data = mutableMapOf<String, String>()
        override fun get(key: String): String? = data[key]
        override fun put(key: String, value: String) {
            data[key] = value
        }
        override fun remove(key: String) {
            data.remove(key)
        }
    }

    private lateinit var server: MockWebServer
    private lateinit var client: ApiClient
    private lateinit var session: SessionStore
    private lateinit var contextRepo: ContextRepository

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        session = SessionStore(MemoryStore(), FakeCipher())
        // Production's client expects TLS 1.2 only; MockWebServer is plain HTTP,
        // so we inject a client that may speak cleartext.
        val testHttp = OkHttpClient.Builder()
            .connectionSpecs(listOf(ConnectionSpec.CLEARTEXT))
            .build()
        client = ApiClient(server.url("/").toString(), session, testHttp)
        contextRepo = ContextRepository(client)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `loadContext parses server context with all fields`() = runBlocking {
        server.enqueue(
            MockResponse().setBody(
                """{
                    "operator": {
                        "id": "op-1",
                        "name": "Demo Bus Co",
                        "slug": "demo-bus",
                        "country": "Uganda",
                        "status": "approved",
                        "currency": "UGX"
                    },
                    "user": {
                        "id": "u-1",
                        "email": "operator@example.com",
                        "role": "operator"
                    },
                    "server_time": "2026-11-19T10:00:00Z",
                    "app": {
                        "min_version": "1.0.0",
                        "latest_version": "2.0.0",
                        "apk_url": "https://example.com/pos.apk"
                    }
                }""",
            ),
        )

        val context = contextRepo.loadContext()

        val request = server.takeRequest()
        assertEquals("GET", request.method)
        assertEquals("/api/pos/context", request.path)

        assertNotNull(context.operator)
        assertEquals("op-1", context.operator?.id)
        assertEquals("Demo Bus Co", context.operator?.name)
        assertEquals("demo-bus", context.operator?.slug)
        assertEquals("Uganda", context.operator?.country)
        assertEquals("approved", context.operator?.status)
        assertEquals("UGX", context.operator?.currency)

        assertNotNull(context.user)
        assertEquals("u-1", context.user?.id)
        assertEquals("operator@example.com", context.user?.email)
        assertEquals("operator", context.user?.role)

        assertEquals("2026-11-19T10:00:00Z", context.serverTime)

        assertNotNull(context.app)
        assertEquals("1.0.0", context.app?.minVersion)
        assertEquals("2.0.0", context.app?.latestVersion)
        assertEquals("https://example.com/pos.apk", context.app?.apkUrl)
    }

    @Test
    fun `loadContext returns empty context when server returns empty body`() = runBlocking {
        server.enqueue(MockResponse().setBody("{}"))

        val context = contextRepo.loadContext()

        assertEquals(null, context.operator)
        assertEquals(null, context.user)
        assertEquals("", context.today)
        assertEquals("UGX", context.currency)
    }

    @Test
    fun `currency defaults to UGX when operator is missing`() = runBlocking {
        server.enqueue(MockResponse().setBody("{}"))

        val context = contextRepo.loadContext()

        assertEquals("UGX", context.currency)
    }

    @Test
    fun `today parses server_time in local timezone`() = runBlocking {
        // 2026-11-19T10:00:00Z in Kampala (UTC+3) = 2026-11-19
        server.enqueue(
            MockResponse().setBody(
                """{"server_time": "2026-11-19T10:00:00Z"}""",
            ),
        )

        val context = contextRepo.loadContext()

        // Parse the expected date based on system default timezone
        val expectedDate = java.time.Instant.parse("2026-11-19T10:00:00Z")
            .atZone(ZoneId.systemDefault())
            .toLocalDate()
            .toString()

        assertEquals(expectedDate, context.today)
        assertEquals(expectedDate, context.todayParsed.toString())
    }
}