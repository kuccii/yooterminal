package com.yooterminal.pos.auth

import com.yooterminal.pos.data.Company

/**
 * Picks which company the operator uses, based on how many they own and whether
 * the device already has a saved selection.
 *
 * The rules are:
 * - None → no pick, the operator has no company linked
 * - One → that company, saved slug is ignored
 * - Many → if a saved slug matches one of the options, resume that one;
 *          otherwise return null so the UI can show a picker dialog
 */
object CompanyChoice {

    /** Returns the chosen operator, or null when the operator must choose. */
    fun pick(resolution: OperatorResolution, savedSlug: String?): OperatorSummary? = when (resolution) {
        is OperatorResolution.None -> null
        is OperatorResolution.One -> resolution.operator
        is OperatorResolution.Many -> {
            if (savedSlug != null) {
                resolution.operators.find { it.slug == savedSlug }
            } else {
                null
            }
        }
    }
}

/** Maps an [OperatorSummary] to a [Company] for persistence. */
fun OperatorSummary.toCompany(): Company = Company(
    id = id,
    name = name,
    slug = slug,
    country = country,
    status = status,
)