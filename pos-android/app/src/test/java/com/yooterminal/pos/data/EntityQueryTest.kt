package com.yooterminal.pos.data

import java.net.URLDecoder
import org.junit.Assert.assertEquals
import org.junit.Test

class EntityQueryTest {

    @Test
    fun `encodes filter sort limit and fields like the web client`() {
        val query = EntityQuery(
            filter = linkedMapOf("operator_slug" to "kigali-coach", "travel_date" to mapOf("\$gte" to "2026-11-01")),
            sort = "-travel_date",
            limit = 60,
            fields = listOf("id", "booking_ref"),
        )
        val params = parseQuery(query.toQueryString())
        assertEquals("""{"operator_slug":"kigali-coach","travel_date":{"${'$'}gte":"2026-11-01"}}""", params["filter"])
        assertEquals("-travel_date", params["sort"])
        assertEquals("60", params["limit"])
        assertEquals("id,booking_ref", params["fields"])
    }

    @Test
    fun `empty query is an empty string`() {
        assertEquals("", EntityQuery().toQueryString())
    }

    @Test
    fun `quotes and spaces are url-encoded, not dropped`() {
        val params = parseQuery(EntityQuery(filter = mapOf("booking_ref" to "BL 7K&2")).toQueryString())
        assertEquals("""{"booking_ref":"BL 7K&2"}""", params["filter"])
    }

    @Test
    fun `numbers survive filter serialization`() {
        val params = parseQuery(EntityQuery(filter = mapOf("price" to 100)).toQueryString())
        assertEquals("""{"price":100}""", params["filter"])
    }

    /** Splits a query string on `&` and URL-decodes each value, like the server would. */
    private fun parseQuery(query: String): Map<String, String> {
        val body = query.removePrefix("?")
        if (body.isEmpty()) return emptyMap()
        return body.split("&").associate { part ->
            val separator = part.indexOf('=')
            part.substring(0, separator) to URLDecoder.decode(part.substring(separator + 1), "UTF-8")
        }
    }
}
