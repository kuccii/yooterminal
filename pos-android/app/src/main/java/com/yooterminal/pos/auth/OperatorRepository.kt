package com.yooterminal.pos.auth

import com.yooterminal.pos.data.EntityQuery
import com.yooterminal.pos.data.EntitySource

/**
 * The company this till belongs to, as much of the `Operator` row as the app needs.
 *
 * [status] is never null: an absent column means the application has not been
 * reviewed yet, and [PENDING] is what makes the UI show the review banner.
 */
data class OperatorSummary(
    val id: String,
    val name: String,
    val slug: String,
    val country: String?,
    val status: String,
) {
    companion object {
        const val PENDING = "pending"
    }
}

/** What one signed-in account maps to: no company, exactly one, or a choice to make. */
sealed interface OperatorResolution {
    data object None : OperatorResolution
    data class One(val operator: OperatorSummary) : OperatorResolution
    data class Many(val operators: List<OperatorSummary>) : OperatorResolution
}

/**
 * Finds the companies an account owns.
 *
 * The filter is the same one `server/posContext.js` uses — `lower(owner_email) =
 * lower(?)` — spelled here as a lower-cased value so a mixed-case login still
 * matches. Rows the server cannot route to (no `slug`, or no `id`/`name`) are
 * dropped rather than shown as a company the app could never load.
 */
class OperatorRepository(private val entities: EntitySource) {

    suspend fun resolve(email: String): OperatorResolution {
        val rows = entities.list(
            OPERATOR_ENTITY,
            EntityQuery(
                filter = mapOf("owner_email" to email.lowercase()),
                sort = "name",
                limit = PAGE_LIMIT,
            ),
        )

        val operators = rows.mapNotNull { it.toOperatorSummary() }
            .sortedBy { it.name.lowercase() }

        return when {
            operators.isEmpty() -> OperatorResolution.None
            operators.size == 1 -> OperatorResolution.One(operators.single())
            else -> OperatorResolution.Many(operators)
        }
    }

    private companion object {

        const val OPERATOR_ENTITY = "Operator"

        /** One owner running more companies than this needs a different screen. */
        const val PAGE_LIMIT = 200
    }
}

private fun Map<String, Any?>.toOperatorSummary(): OperatorSummary? {
    val id = string("id") ?: return null
    val name = string("name") ?: return null
    val slug = string("slug") ?: return null
    return OperatorSummary(
        id = id,
        name = name,
        slug = slug,
        country = string("country"),
        status = string("status") ?: OperatorSummary.PENDING,
    )
}

/** A non-blank string column, or null when it is absent, blank or another type. */
private fun Map<String, Any?>.string(key: String): String? =
    (this[key] as? String)?.takeIf { it.isNotBlank() }
