package com.yooterminal.pos.data

import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.Types
import java.lang.reflect.Type
import java.net.URLEncoder

/**
 * The entity API the operator app reads and writes through.
 *
 * Rows are handed back as raw snake_case maps on purpose: the server owns the column
 * set, and a screen that only needs `booking_ref` should not pay for a model with every
 * column. [toBooking] is the typed view for the booking screens.
 */
interface EntitySource {

    /** `GET /api/entities/{entity}{query}` — the server's `items` array. */
    suspend fun list(entity: String, query: EntityQuery = EntityQuery()): List<Map<String, Any?>>

    /** `POST /api/entities/{entity}/aggregate` — the server's `rows` array. */
    suspend fun aggregate(entity: String, request: AggregateRequest): List<Map<String, Any?>>

    /** `PATCH /api/entities/{entity}/{id}` — the updated row, as the server returns it. */
    suspend fun update(entity: String, id: String, patch: Map<String, Any?>): Map<String, Any?>
}

/**
 * [EntitySource] over [ApiClient].
 *
 * Paths and bodies mirror `server/entities.js`: a list answers `{"items":[...],"count":N}`,
 * an aggregate answers `{"rows":[...]}`, and an update answers the row itself. Reading a
 * blank body as "no rows" keeps a screen alive when a proxy or a sleepy till drops the
 * payload; malformed JSON still throws rather than masquerading as an empty list.
 */
class HttpEntitySource(private val client: ApiClient) : EntitySource {

    override suspend fun list(entity: String, query: EntityQuery): List<Map<String, Any?>> {
        val body = client.get("/api/entities/$entity" + query.toQueryString())
        return collection(body, "items")
    }

    override suspend fun aggregate(
        entity: String,
        request: AggregateRequest,
    ): List<Map<String, Any?>> {
        val body = client.post("/api/entities/$entity/aggregate", Json.encode(request.toBody()))
        return collection(body, "rows")
    }

    override suspend fun update(
        entity: String,
        id: String,
        patch: Map<String, Any?>,
    ): Map<String, Any?> {
        val path = "/api/entities/$entity/" + URLEncoder.encode(id, "UTF-8")
        val body = client.patch(path, Json.encode(patch))
        if (body.isBlank()) return emptyMap()
        return Json.decode(ROW_TYPE, body)
    }

    /**
     * The one named array of a list or aggregate response. A blank body, or a body
     * without [key], means "nothing to show" rather than a crash.
     */
    private fun collection(body: String, key: String): List<Map<String, Any?>> {
        if (body.isBlank()) return emptyList()
        val envelope: Map<String, Any?> = Json.decode(ROW_TYPE, body)
        val array = envelope[key] ?: return emptyList()
        return rowsAdapter.fromJsonValue(array) ?: emptyList()
    }

    private companion object {

        val ROW_TYPE: Type =
            Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)

        val LIST_TYPE: Type = Types.newParameterizedType(
            List::class.java,
            Map::class.java,
            String::class.java,
            Any::class.java,
        )

        /** Re-reads the envelope's array as typed rows, with Moshi checking the shape. */
        val rowsAdapter: JsonAdapter<List<Map<String, Any?>>> = Json.moshi.adapter(LIST_TYPE)
    }
}

/**
 * The aggregate body exactly as `server/entities.js` destructures it. Null and empty
 * inputs are omitted so the server falls back to its own defaults instead of being
 * asked to group by "" or sum nothing.
 */
private fun AggregateRequest.toBody(): Map<String, Any?> {
    val body = linkedMapOf<String, Any?>()
    if (query.isNotEmpty()) body["query"] = query
    if (!groupBy.isNullOrEmpty()) body["groupBy"] = groupBy
    if (sum.isNotEmpty()) body["sum"] = sum
    if (!avg.isNullOrEmpty()) body["avg"] = avg
    if (!sort.isNullOrEmpty()) body["sort"] = sort
    if (limit != null) body["limit"] = limit
    return body
}
