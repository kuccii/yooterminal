package com.yooterminal.pos.data

import com.squareup.moshi.Types
import kotlinx.coroutines.test.runTest
import okhttp3.ConnectionSpec
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.lang.reflect.Type

class EntitySourceTest {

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

    private val rowType: Type =
        Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)

    private lateinit var server: MockWebServer
    private lateinit var source: HttpEntitySource

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        val session = SessionStore(MemoryStore(), FakeCipher())
        // Production's client is TLS 1.2 only; MockWebServer is plain HTTP, so the
        // test injects the one client that may speak cleartext (as ApiClientTest does).
        val testHttp = OkHttpClient.Builder()
            .connectionSpecs(listOf(ConnectionSpec.CLEARTEXT))
            .build()
        source = HttpEntitySource(ApiClient(server.url("/").toString(), session, testHttp))
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `list reads items and tolerates an empty body`() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """{"items":[{"id":"42","booking_ref":"BR-1","status":"confirmed"}],"count":1}""",
            ),
        )
        server.enqueue(MockResponse().setBody("""{"items":[]}"""))

        val rows = source.list("Booking", EntityQuery(filter = mapOf("operator_slug" to "demo")))

        val request = server.takeRequest()
        assertEquals("GET", request.method)
        assertEquals(
            "/api/entities/Booking?filter=%7B%22operator_slug%22%3A%22demo%22%7D",
            request.path,
        )
        assertEquals(1, rows.size)
        assertEquals("42", rows.single()["id"])
        assertEquals("BR-1", rows.single()["booking_ref"])
        assertEquals("confirmed", rows.single()["status"])

        // A default query appends nothing, and an empty items array is zero rows.
        assertEquals(emptyList<Map<String, Any?>>(), source.list("Booking"))
        assertEquals("/api/entities/Booking", server.takeRequest().path)
    }

    @Test
    fun `aggregate posts the request body and reads rows`() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """{"rows":[{"_id":"Kampala","count":2,"sum_amount":240000}]}""",
            ),
        )

        val rows = source.aggregate(
            "Booking",
            AggregateRequest(
                query = mapOf("operator_slug" to "demo"),
                groupBy = "origin_city",
                sum = listOf("amount"),
                limit = 10,
            ),
        )

        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/api/entities/Booking/aggregate", request.path)
        val body: Map<String, Any?> = Json.decode(rowType, request.body.readUtf8())
        // Exactly the server's keys; avg/sort are null here and must be omitted.
        assertEquals(setOf("query", "groupBy", "sum", "limit"), body.keys)
        assertEquals(mapOf("operator_slug" to "demo"), body["query"])
        assertEquals("origin_city", body["groupBy"])
        assertEquals(listOf("amount"), body["sum"])
        assertEquals(10.0, (body["limit"] as Number).toDouble(), 0.0)

        assertEquals(1, rows.size)
        assertEquals("Kampala", rows.single()["_id"])
        assertEquals(2.0, (rows.single()["count"] as Number).toDouble(), 0.0)
        assertEquals(240000.0, (rows.single()["sum_amount"] as Number).toDouble(), 0.0)
    }

    @Test
    fun `update patches the encoded id and returns the row`() = runTest {
        server.enqueue(
            MockResponse().setBody("""{"id":"42","booking_ref":"BR-1","validated":true}"""),
        )

        val row = source.update("Booking", "42", mapOf("validated" to true))

        val request = server.takeRequest()
        assertEquals("PATCH", request.method)
        assertEquals("/api/entities/Booking/42", request.path)
        val patch: Map<String, Any?> = Json.decode(rowType, request.body.readUtf8())
        assertEquals(mapOf("validated" to true), patch)
        assertEquals("42", row["id"])
        assertEquals("BR-1", row["booking_ref"])
        assertEquals(true, row["validated"])
    }

    @Test
    fun `a booking row decodes passengers, seats and validated`() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """
                {"items":[
                  {"id":"42","booking_ref":"BR-1","status":"confirmed",
                   "travel_date":"2026-12-08","departure_time":"07:30",
                   "origin_city":"Kampala","destination_city":"Mbarara",
                   "operator_slug":"demo-coach","operator_name":"Demo Coach",
                   "seats":["A1","A2"],
                   "passengers":[{"name":"Asha","seat":"A1"},{"name":null,"seat":"A2"}],
                   "amount":120000,"currency":"UGX","contact_name":"Asha N",
                   "contact_phone":"+256700000000","validated":true},
                  {"id":"43","booking_ref":"BR-2"},
                  {"id":"44","booking_ref":"BR-3","seats":"A1,A2","passengers":{"name":"Asha"}}
                ],"count":3}
                """.trimIndent(),
            ),
        )

        val rows = source.list("Booking")

        val booking = requireNotNull(rows[0].toBooking())
        assertEquals("42", booking.id)
        assertEquals("BR-1", booking.bookingRef)
        assertEquals("confirmed", booking.status)
        assertEquals("2026-12-08", booking.travelDate)
        assertEquals("07:30", booking.departureTime)
        assertEquals("Kampala", booking.originCity)
        assertEquals("Mbarara", booking.destinationCity)
        assertEquals("demo-coach", booking.operatorSlug)
        assertEquals("Demo Coach", booking.operatorName)
        assertEquals(listOf("A1", "A2"), booking.seats)
        assertEquals(
            listOf(Passenger(name = "Asha", seat = "A1"), Passenger(name = null, seat = "A2")),
            booking.passengers,
        )
        assertEquals(120000.0, requireNotNull(booking.amount), 0.0)
        assertEquals("UGX", booking.currency)
        assertEquals("Asha N", booking.contactName)
        assertEquals("+256700000000", booking.contactPhone)
        assertEquals(true, booking.validated)

        // Columns the server omitted normalize to empty lists, not to null.
        val minimal = requireNotNull(rows[1].toBooking())
        assertEquals("43", minimal.id)
        assertEquals(emptyList<String>(), minimal.seats)
        assertEquals(emptyList<Passenger>(), minimal.passengers)
        assertNull(minimal.validated)

        // Malformed JSON columns collapse to empty lists instead of failing the row.
        val malformed = requireNotNull(rows[2].toBooking())
        assertEquals(emptyList<String>(), malformed.seats)
        assertEquals(emptyList<Passenger>(), malformed.passengers)
    }

    @Test
    fun `a row without a booking_ref decodes to null`() {
        assertNull(mapOf("id" to "42", "status" to "confirmed").toBooking())
        assertNull(mapOf("id" to "42", "booking_ref" to "   ").toBooking())
        assertNull(mapOf("booking_ref" to "BR-1").toBooking())
    }
}
