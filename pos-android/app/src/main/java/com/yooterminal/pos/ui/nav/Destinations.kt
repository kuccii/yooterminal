package com.yooterminal.pos.ui.nav

/** Navigation destination groups. */
enum class NavGroup {
    /** Bottom navigation bar - always visible. */
    BOTTOM,
    /** More menu - additional destinations. */
    MORE
}

/**
 * A navigation destination for the bottom bar or more menu.
 */
enum class Destination(val id: String, val title: String, val group: NavGroup) {
    SELL("sell", "Sell", NavGroup.BOTTOM),
    OVERVIEW("overview", "Overview", NavGroup.BOTTOM),
    TICKETS("tickets", "Tickets", NavGroup.BOTTOM),
    VALIDATE("validate", "Validate", NavGroup.BOTTOM),
    MORE("more", "More", NavGroup.BOTTOM),
    TIMETABLE("timetable", "Timetable", NavGroup.MORE),
    FLEET("fleet", "Fleet", NavGroup.MORE),
    SEATS("seats", "Seats", NavGroup.MORE),
    EARNINGS("earnings", "Earnings", NavGroup.MORE),
    REPORTS("reports", "Reports", NavGroup.MORE),
    CUSTOMERS("customers", "Customers", NavGroup.MORE),
    COUPONS("coupons", "Coupons", NavGroup.MORE),
    SETTINGS("settings", "Settings", NavGroup.MORE),
}

/**
 * Navigation destination registry.
 */
object Destinations {
    val BOTTOM: List<Destination> = listOf(
        Destination.SELL,
        Destination.OVERVIEW,
        Destination.TICKETS,
        Destination.VALIDATE,
        Destination.MORE,
    )

    val MORE: List<Destination> = listOf(
        Destination.TIMETABLE,
        Destination.FLEET,
        Destination.SEATS,
        Destination.EARNINGS,
        Destination.REPORTS,
        Destination.CUSTOMERS,
        Destination.COUPONS,
        Destination.SETTINGS,
    )

    fun byId(id: String): Destination? = Destination.values().find { it.id == id }
}