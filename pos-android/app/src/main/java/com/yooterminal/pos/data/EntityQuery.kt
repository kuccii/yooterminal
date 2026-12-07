package com.yooterminal.pos.data

import java.net.URLEncoder

/**
 * Mirrors `buildQuery` in `src/api/client.js`: the filter travels as JSON, `fields` as a
 * comma-separated list, and nothing is appended when it has no value.
 */
data class EntityQuery(
    val filter: Map<String, Any?> = emptyMap(),
    val sort: String? = null,
    val limit: Int? = null,
    val fields: List<String> = emptyList(),
) {

    fun toQueryString(): String {
        val parts = mutableListOf<String>()
        if (filter.isNotEmpty()) parts += "filter=" + urlEncode(Json.encode(filter))
        if (!sort.isNullOrEmpty()) parts += "sort=" + urlEncode(sort)
        if (limit != null) parts += "limit=" + limit
        if (fields.isNotEmpty()) parts += "fields=" + urlEncode(fields.joinToString(","))
        return if (parts.isEmpty()) "" else "?" + parts.joinToString("&")
    }
}

/**
 * Body of `POST /entities/:name/aggregate`. Kept beside [EntityQuery] because every
 * later data-layer call reaches for one or the other.
 */
data class AggregateRequest(
    val query: Map<String, Any?> = emptyMap(),
    val groupBy: String? = null,
    val sum: List<String> = emptyList(),
    val avg: String? = null,
    val sort: String? = null,
    val limit: Int? = null,
)

private fun urlEncode(value: String): String = URLEncoder.encode(value, "UTF-8")
