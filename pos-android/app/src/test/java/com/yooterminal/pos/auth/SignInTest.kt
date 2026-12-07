package com.yooterminal.pos.auth

import com.squareup.moshi.Types
import com.yooterminal.pos.data.AggregateRequest
import com.yooterminal.pos.data.ApiClient
import com.yooterminal.pos.data.EntityQuery
import com.yooterminal.pos.data.EntitySource
import com.yooterminal.pos.data.InvalidCredentialsException
import com.yooterminal.pos.data.Json
import com.yooterminal.pos.data.KeyValueStore
import com.yooterminal.pos.data.SessionStore
import com.yooterminal.pos.data.TokenCipher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import okhttp3.ConnectionSpec
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.lang.reflect.Type

class SignInTest {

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

    /** The entity API with canned rows, recording the one query the repository built. */
    private class FakeEntities(private val rows: List<Map<String, Any?>>) : EntitySource {

        var lastEntity: String? = null
        var lastQuery: EntityQuery? = null

        override suspend fun list(entity: String, query: EntityQuery): List<Map<String, Any?>> {
            lastEntity = entity
            lastQuery = query
            return rows
        }

        override suspend fun aggregate(
            entity: String,
            request: AggregateRequest,
        ): List<Map<String, Any?>> = error("aggregate is not used when resolving a company")

        override suspend fun update(
            entity: String,
            id: String,
            patch: Map<String, Any?>,
        ): Map<String, Any?> = error("update is not used when resolving a company")
    }

    private val rowType: Type =
        Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)

    private lateinit var server: MockWebServer
    private lateinit var session: SessionStore
    private lateinit var api: AuthApi

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        session = SessionStore(MemoryStore(), FakeCipher())
        // Production's client is TLS 1.2 only; MockWebServer is plain HTTP, so the
        // test injects the one client that may speak cleartext (as ApiClientTest does).
        val testHttp = OkHttpClient.Builder()
            .connectionSpecs(listOf(ConnectionSpec.CLEARTEXT))
            .build()
        api = AuthApi(ApiClient(server.url("/").toString(), session, testHttp), session)
    }

    @After
    fun tearDown() {
        // One test shuts the server down early to force a transport failure.
        runCatching { server.shutdown() }
    }

    private fun operatorRow(
        id: String,
        name: String,
        slug: String? = name.lowercase().replace(' ', '-'),
        country: String? = null,
        status: String? = null,
    ): Map<String, Any?> = buildMap {
        put("id", id)
        put("name", name)
        put("owner_email", "ops@example.com")
        if (slug != null) put("slug", slug)
        if (country != null) put("country", country)
        if (status != null) put("status", status)
    }

    /** Waits for the view model to leave Idle/Loading and report a terminal state. */
    private suspend fun SignInViewModel.awaitSettled(): SignInState =
        state.first { it is SignInState.Error || it is SignInState.SignedIn }

    // --- AuthApi ---------------------------------------------------------------

    @Test
    fun `sign-in posts the credentials unauthenticated and saves the token`() = runTest {
        // A stale session must not be sent with the sign-in, and must be replaced.
        session.save("stale-token", "stale@example.com")
        server.enqueue(
            MockResponse().setBody(
                """
                {"token":"tok-abc","user":{"id":"u1","email":"ops@example.com","name":"Asha Nakato"}}
                """.trimIndent(),
            ),
        )

        val result = api.signIn("ops@example.com", "hunter2")

        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/api/auth/sign-in/email", request.path)
        assertNull(request.getHeader("Authorization"))
        val body: Map<String, Any?> = Json.decode(rowType, request.body.readUtf8())
        assertEquals(setOf("email", "password"), body.keys)
        assertEquals("ops@example.com", body["email"])
        assertEquals("hunter2", body["password"])

        assertEquals(SignInResult("tok-abc", "ops@example.com", "Asha Nakato"), result)
        assertEquals("tok-abc", session.token())
        assertEquals("ops@example.com", session.email())
    }

    @Test
    fun `bad credentials surface InvalidCredentials and store nothing`() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(401).setBody("""{"error":"Invalid email or password"}"""),
        )

        val error = runCatching { api.signIn("ops@example.com", "wrong") }.exceptionOrNull()

        assertTrue(error is InvalidCredentialsException)
        assertNull(session.token())
        assertNull(session.email())
    }

    // --- OperatorRepository ----------------------------------------------------

    @Test
    fun `resolve returns None for zero companies`() = runTest {
        val empty = FakeEntities(emptyList())

        assertEquals(OperatorResolution.None, OperatorRepository(empty).resolve("ops@example.com"))

        assertEquals("Operator", empty.lastEntity)
        val query = requireNotNull(empty.lastQuery)
        assertEquals("name", query.sort)
        assertEquals(200, query.limit)

        // A row with no slug cannot be routed to, so it is not a company either.
        val slugless = FakeEntities(listOf(operatorRow(id = "9", name = "Draft Co", slug = null)))
        assertEquals(OperatorResolution.None, OperatorRepository(slugless).resolve("ops@example.com"))
    }

    @Test
    fun `resolve returns One for a single company`() = runTest {
        val repo = OperatorRepository(
            FakeEntities(
                listOf(
                    operatorRow(
                        id = "7",
                        name = "Rwenzori Express",
                        slug = "rwenzori-express",
                        country = "Uganda",
                        status = "active",
                    ),
                ),
            ),
        )

        assertEquals(
            OperatorResolution.One(
                OperatorSummary(
                    id = "7",
                    name = "Rwenzori Express",
                    slug = "rwenzori-express",
                    country = "Uganda",
                    status = "active",
                ),
            ),
            repo.resolve("ops@example.com"),
        )

        // A company the admin has not reviewed yet carries no status; the app
        // shows the review banner based on this fallback.
        val unreviewed = OperatorRepository(
            FakeEntities(listOf(operatorRow(id = "8", name = "New Co", slug = "new-co"))),
        ).resolve("ops@example.com") as OperatorResolution.One
        assertEquals("pending", unreviewed.operator.status)
        assertNull(unreviewed.operator.country)
    }

    @Test
    fun `resolve returns Many sorted by name for several companies`() = runTest {
        val repo = OperatorRepository(
            FakeEntities(
                listOf(
                    operatorRow(id = "2", name = "Zebra Coaches", slug = "zebra", status = "active"),
                    operatorRow(id = "1", name = "Alpine Coaches", slug = "alpine", status = "active"),
                    operatorRow(id = "3", name = "Mountain Coaches", slug = "mountain", country = "Rwanda"),
                ),
            ),
        )

        val many = repo.resolve("ops@example.com") as OperatorResolution.Many

        assertEquals(
            listOf("Alpine Coaches", "Mountain Coaches", "Zebra Coaches"),
            many.operators.map { it.name },
        )
        assertEquals(listOf("active", "pending", "active"), many.operators.map { it.status })
    }

    @Test
    fun `resolve matches the owner email case-insensitively`() = runTest {
        val entities = FakeEntities(listOf(operatorRow(id = "7", name = "Rwenzori Express")))

        OperatorRepository(entities).resolve("Operator@Example.COM")

        assertEquals(
            mapOf<String, Any?>("owner_email" to "operator@example.com"),
            requireNotNull(entities.lastQuery).filter,
        )
    }

    // --- SignInViewModel -------------------------------------------------------

    @Test
    fun `the view model signs in and resolves the operator company`() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """
                {"token":"tok-abc","user":{"id":"u1","email":"ops@example.com","name":"Asha"}}
                """.trimIndent(),
            ),
        )
        val vm = SignInViewModel(
            auth = api,
            operators = OperatorRepository(
                FakeEntities(listOf(operatorRow(id = "7", name = "Rwenzori Express", slug = "rwenzori"))),
            ),
            scope = backgroundScope,
        )

        vm.signIn("ops@example.com", "hunter2")

        val signedIn = vm.awaitSettled() as SignInState.SignedIn
        assertEquals(
            OperatorResolution.One(
                OperatorSummary("7", "Rwenzori Express", "rwenzori", null, "pending"),
            ),
            signedIn.resolution,
        )
    }

    @Test
    fun `the view model maps a rejected sign-in to a readable error`() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(401).setBody("""{"error":"Invalid email or password"}"""),
        )
        val vm = SignInViewModel(api, OperatorRepository(FakeEntities(emptyList())), backgroundScope)

        vm.signIn("ops@example.com", "wrong")

        assertEquals(SignInState.Error("Invalid email or password"), vm.awaitSettled())
    }

    @Test
    fun `the view model maps a transport failure to a retry message`() = runTest {
        server.shutdown()
        val vm = SignInViewModel(api, OperatorRepository(FakeEntities(emptyList())), backgroundScope)

        vm.signIn("ops@example.com", "hunter2")

        assertEquals(
            SignInState.Error("No connection. Check the network and retry."),
            vm.awaitSettled(),
        )
    }

    @Test
    fun `the view model maps a server HTTP error to the server message`() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(500).setBody("""{"error":"Server overloaded, try again later"}"""),
        )
        val vm = SignInViewModel(api, OperatorRepository(FakeEntities(emptyList())), backgroundScope)

        vm.signIn("ops@example.com", "hunter2")

        assertEquals(
            SignInState.Error("Server overloaded, try again later"),
            vm.awaitSettled(),
        )
    }
}
