package com.yooterminal.pos.data

import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.Moshi
import java.lang.reflect.Type

/**
 * Single Moshi entry point for the app.
 *
 * Deliberately a plain builder: every model uses `@JsonClass(generateAdapter = true)`,
 * so no reflection or `KotlinJsonAdapterFactory` is needed (and neither works on the
 * Sunmi V1 without shipping kotlin-reflect).
 */
object Json {

    val moshi: Moshi = Moshi.Builder().build()

    private val anyAdapter: JsonAdapter<Any> = moshi.adapter(Any::class.java)

    @Suppress("UNCHECKED_CAST")
    fun <T> decode(type: Type, text: String): T = moshi.adapter<Any>(type).fromJson(text) as T

    fun encode(value: Any): String = anyAdapter.toJson(value)
}
