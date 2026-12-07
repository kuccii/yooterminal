package com.yooterminal.pos.data

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import okhttp3.ConnectionSpec
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.UnknownServiceException

@OptIn(ExperimentalCoroutinesApi::class)
class ApiClientTest {

    private class FakeCipher : TokenCipher {
        override fun encrypt(plain: String) = "enc:$plain"
        override fun decrypt(blob: String) = blob.removePrefix("enc:").takeIf { blob.startsWith("enc:") }
    }

    private class MemoryStore : KeyValueStore {
        val data = mutableMapOf<String, String>()

        override fun get(key: String): String? = data[key]

        override fun put(key: String, value: String) {
            data[key] = value
        }

        override fun remove(key: String) {
            data.remove(key)
        }
    }

    private lateinit var server: MockWebServer
    private lateinit var session: SessionStore
    private lateinit var client: ApiClient

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        session = SessionStore(MemoryStore(), FakeCipher())
        // Production's client is TLS 1.2 only; MockWebServer is plain HTTP,
        // so the test injects the one client that may speak cleartext.
        val testHttp = OkHttpClient.Builder()
            .connectionSpecs(listOf(ConnectionSpec.CLEARTEXT))
            .build()
        client = ApiClient(server.url("/").toString(), session, testHttp)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `adds the bearer token to authenticated requests`() = runTest {
        session.save("tok-123", "a@b.c")
        server.enqueue(MockResponse().setBody("""{"ok":true}"""))

        val body = client.get("/bookings")

        val request = server.takeRequest()
        assertEquals("Bearer tok-123", request.getHeader("Authorization"))
        assertEquals("/bookings", request.path)
        assertEquals("""{"ok":true}""", body)
    }

    @Test
    fun `a 401 on an authenticated request clears the session and emits AuthExpired`() = runTest {
        session.save("tok-123", "a@b.c")
        val signal = CompletableDeferred<Unit>()
        val collector = launch(UnconfinedTestDispatcher(testScheduler)) {
            AuthEvents.expired.collect { signal.complete(Unit) }
        }
        server.enqueue(MockResponse().setResponseCode(401).setBody("""{"error":"Session expired"}"""))

        val error = runCatching { client.get("/bookings") }.exceptionOrNull()

        assertTrue(error is AuthExpiredException)
        assertEquals(401, (error as ApiException).status)
        assertNull(session.token())
        assertNull(session.email())
        signal.await()
        collector.cancel()
    }

    @Test
    fun `a 401 on sign-in does not clear the session and throws InvalidCredentials`() = runTest {
        session.save("tok-123", "a@b.c")
        val signals = mutableListOf<Unit>()
        val collector = launch(UnconfinedTestDispatcher(testScheduler)) {
            AuthEvents.expired.collect { signals += Unit }
        }
        server.enqueue(MockResponse().setResponseCode(401).setBody("""{"error":"Invalid email or password"}"""))

        val error = runCatching {
            client.postUnauthenticated("/auth/sign-in", """{"email":"a@b.c"}""")
        }.exceptionOrNull()

        assertTrue(error is InvalidCredentialsException)
        assertEquals(401, (error as ApiException).status)
        assertEquals("tok-123", session.token())
        assertEquals("a@b.c", session.email())
        assertTrue(signals.isEmpty())
        assertNull(server.takeRequest().getHeader("Authorization"))
        collector.cancel()
    }

    @Test
    fun `non-2xx surfaces the server message from error or message`() = runTest {
        server.enqueue(MockResponse().setResponseCode(400).setBody("""{"error":"Bad seat"}"""))
        server.enqueue(MockResponse().setResponseCode(422).setBody("""{"message":"No bus"}"""))
        server.enqueue(MockResponse().setResponseCode(500).setBody("not json"))

        val fromError = runCatching { client.get("/bookings") }.exceptionOrNull()
        assertTrue(fromError is ApiException)
        assertEquals(400, (fromError as ApiException).status)
        assertEquals("Bad seat", fromError.message)

        val fromMessage = runCatching { client.get("/bookings") }.exceptionOrNull()
        assertTrue(fromMessage is ApiException)
        assertEquals(422, (fromMessage as ApiException).status)
        assertEquals("No bus", fromMessage.message)

        val fallback = runCatching { client.get("/bookings") }.exceptionOrNull()
        assertTrue(fallback is ApiException)
        assertEquals(500, (fallback as ApiException).status)
        assertEquals("Request failed (500)", fallback.message)
    }

    @Test
    fun `no token means no Authorization header`() = runTest {
        server.enqueue(MockResponse().setBody("{}"))

        client.get("/bookings")

        assertNull(server.takeRequest().getHeader("Authorization"))
    }

    @Test
    fun `http is rejected before a request is made`() = runTest {
        val httpBase = server.url("/").toString()
        assertTrue(httpBase.startsWith("http://"))

        val rejectedUrl = runCatching { requireHttpsBaseUrl(httpBase) }.exceptionOrNull()
        assertTrue(rejectedUrl is IllegalArgumentException)

        assertTrue(ApiClient.PRODUCTION_BASE_URL.startsWith("https://"))
        requireHttpsBaseUrl(ApiClient.PRODUCTION_BASE_URL)

        // Prove the production client itself — not just the pure helper — is
        // TLS-only: with the default client it fails on the plain-HTTP origin
        // before any bytes reach the server.
        server.enqueue(MockResponse().setBody("{}"))
        val guardedClient = ApiClient(httpBase, session)
        val transportError = runCatching { guardedClient.get("/bookings") }.exceptionOrNull()

        assertNotNull(transportError)
        assertTrue(transportError is UnknownServiceException)
        assertEquals(0, server.requestCount)
    }
}
