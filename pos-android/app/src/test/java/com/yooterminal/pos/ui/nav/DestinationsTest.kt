package com.yooterminal.pos.ui.nav

import org.junit.Assert.assertEquals
import org.junit.Test

class DestinationsTest {

    @Test
    fun `bottom bar is sell dashboard tickets validate more`() {
        assertEquals(
            listOf("sell", "overview", "tickets", "validate", "more"),
            Destinations.BOTTOM.map { it.id }
        )
    }

    @Test
    fun `more contains the remaining operator areas exactly once`() {
        val ids = Destinations.MORE.map { it.id }
        assertEquals(
            listOf("timetable", "fleet", "seats", "earnings", "reports", "customers", "coupons", "settings"),
            ids
        )
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test
    fun `no destination is in both groups`() {
        val bottomIds = Destinations.BOTTOM.map { it.id }.toSet()
        val moreIds = Destinations.MORE.map { it.id }.toSet()
        assertEquals(emptySet<String>(), bottomIds.intersect(moreIds))
    }

    @Test
    fun `every title is non-blank`() {
        Destinations.BOTTOM.forEach {
            assertEquals("Title should not be blank for ${it.id}", false, it.title.isBlank())
        }
        Destinations.MORE.forEach {
            assertEquals("Title should not be blank for ${it.id}", false, it.title.isBlank())
        }
    }

    @Test
    fun `can find destination by id`() {
        assertEquals("sell", Destinations.byId("sell")?.id)
        assertEquals("overview", Destinations.byId("overview")?.id)
        assertEquals("more", Destinations.byId("more")?.id)
        assertEquals(null, Destinations.byId("nonexistent"))
    }
}