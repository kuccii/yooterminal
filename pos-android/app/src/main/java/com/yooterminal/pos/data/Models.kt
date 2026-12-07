package com.yooterminal.pos.data

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

/**
 * One booking row as the operator app sees it.
 *
 * Column names are the server's snake_case ones, so the generated adapter can decode
 * a row straight from `GET /api/entities/Booking`. Every field except [id] is nullable
 * on purpose: Moshi codegen does not apply Kotlin defaults to missing JSON, the server
 * omits columns a booking never had, and a decoder that insists on them would fail
 * whole rows rather than show what is there.
 *
 * Screens should prefer [toBooking], which tolerates rows the strict adapter cannot
 * (see its KDoc); the generated `BookingJsonAdapter` is for already-clean payloads.
 */
@JsonClass(generateAdapter = true)
data class Booking(
    val id: String,
    @Json(name = "booking_ref") val bookingRef: String? = null,
    @Json(name = "status") val status: String? = null,
    @Json(name = "travel_date") val travelDate: String? = null,
    @Json(name = "departure_time") val departureTime: String? = null,
    @Json(name = "origin_city") val originCity: String? = null,
    @Json(name = "destination_city") val destinationCity: String? = null,
    @Json(name = "operator_slug") val operatorSlug: String? = null,
    @Json(name = "operator_name") val operatorName: String? = null,
    @Json(name = "seats") val seats: List<String>? = null,
    @Json(name = "passengers") val passengers: List<Passenger>? = null,
    @Json(name = "amount") val amount: Double? = null,
    @Json(name = "currency") val currency: String? = null,
    @Json(name = "contact_name") val contactName: String? = null,
    @Json(name = "contact_phone") val contactPhone: String? = null,
    @Json(name = "validated") val validated: Boolean? = null,
)

/** One traveller inside a booking's `passengers` JSON column. Both fields may be absent. */
@JsonClass(generateAdapter = true)
data class Passenger(
    val name: String? = null,
    val seat: String? = null,
)

/**
 * Decodes a raw server row — snake_case keys, exactly as decoded from
 * `{"items":[...]}` — into a [Booking].
 *
 * Returns null when [Booking.id] or `booking_ref` is missing or blank: such a row
 * cannot be validated or printed, so the caller should skip it instead of showing a
 * ticket with no number. `seats`/`passengers` normalize to empty lists when the
 * column is absent or is not the JSON array the server promised, because one odd row
 * must not hide the rest of the manifest.
 */
fun Map<String, Any?>.toBooking(): Booking? {
    // Both identity columns are required; a blank one is as useless as a missing one.
    val id = string("id") ?: return null
    val bookingRef = string("booking_ref") ?: return null

    return Booking(
        id = id,
        bookingRef = bookingRef,
        status = string("status"),
        travelDate = string("travel_date"),
        departureTime = string("departure_time"),
        originCity = string("origin_city"),
        destinationCity = string("destination_city"),
        operatorSlug = string("operator_slug"),
        operatorName = string("operator_name"),
        seats = strings("seats"),
        passengers = passengers("passengers"),
        amount = (this["amount"] as? Number)?.toDouble(),
        currency = string("currency"),
        contactName = string("contact_name"),
        contactPhone = string("contact_phone"),
        validated = this["validated"] as? Boolean,
    )
}

/** A non-blank string column, or null when it is absent, blank or another type. */
private fun Map<String, Any?>.string(key: String): String? =
    (this[key] as? String)?.takeIf { it.isNotBlank() }

/** `seats` is a JSON array of labels; anything else reads as no seats. */
private fun Map<String, Any?>.strings(key: String): List<String> =
    (this[key] as? List<*>)?.mapNotNull { it as? String } ?: emptyList()

/** `passengers` is a JSON array of objects; foreign shapes are skipped, not fatal. */
private fun Map<String, Any?>.passengers(key: String): List<Passenger> =
    (this[key] as? List<*>)
        ?.mapNotNull { element ->
            (element as? Map<*, *>)?.let {
                Passenger(name = it["name"] as? String, seat = it["seat"] as? String)
            }
        }
        ?: emptyList()
