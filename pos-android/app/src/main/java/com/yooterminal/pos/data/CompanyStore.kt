package com.yooterminal.pos.data

import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.JsonClass

/**
 * Represents the company this device operates for.
 */
@JsonClass(generateAdapter = true)
data class Company(
    val id: String,
    val name: String,
    val slug: String,
    val country: String?,
    val status: String,
)

/**
 * Persists the current company selection across app restarts.
 *
 * Stores the company as a JSON blob in a KeyValueStore to ensure atomic writes.
 * If the blob is missing or unparsable, `current()` returns null.
 */
class CompanyStore(private val prefs: KeyValueStore) {

    companion object {
        const val KEY = "company"

        private val companyAdapter: JsonAdapter<Company> = Json.moshi.adapter(Company::class.java)
    }

    /**
     * Saves the company to persistent storage.
     */
    fun save(company: Company) {
        prefs.put(KEY, companyAdapter.toJson(company))
    }

    /**
     * Returns the saved company, or null if not saved or the data is corrupt.
     */
    fun current(): Company? = runCatching {
        prefs.get(KEY)?.let { json -> companyAdapter.fromJson(json) }
    }.getOrNull()

    /**
     * Clears the saved company.
     */
    fun clear() {
        prefs.remove(KEY)
    }
}