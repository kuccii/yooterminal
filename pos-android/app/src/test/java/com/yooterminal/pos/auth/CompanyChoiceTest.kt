package com.yooterminal.pos.auth

import com.yooterminal.pos.auth.OperatorSummary
import com.yooterminal.pos.auth.OperatorResolution
import com.yooterminal.pos.data.Company
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CompanyChoiceTest {

    private fun op(id: String, name: String, slug: String, country: String? = "Uganda", status: String = "approved"): OperatorSummary {
        return OperatorSummary(id, name, slug, country, status)
    }

    @Test
    fun `one company is picked without asking`() = runBlocking {
        val picked = CompanyChoice.pick(OperatorResolution.One(op("1", "Demo Bus", "demo-bus")), savedSlug = "other-slug")
        assertEquals("demo-bus", picked?.slug)
    }

    @Test
    fun `many companies with a saved slug resumes that company`() = runBlocking {
        val picked = CompanyChoice.pick(
            OperatorResolution.Many(listOf(
                op("1", "Demo Bus", "demo-bus"),
                op("2", "Other Co", "other-co"),
            )),
            savedSlug = "demo-bus"
        )
        assertEquals("demo-bus", picked?.slug)
    }

    @Test
    fun `many companies with no saved slug needs a choice`() = runBlocking {
        val picked = CompanyChoice.pick(
            OperatorResolution.Many(listOf(
                op("1", "Demo Bus", "demo-bus"),
                op("2", "Other Co", "other-co"),
            )),
            savedSlug = null
        )
        assertNull(picked)
    }

    @Test
    fun `many companies with a stale saved slug needs a choice`() = runBlocking {
        val picked = CompanyChoice.pick(
            OperatorResolution.Many(listOf(
                op("1", "Demo Bus", "demo-bus"),
                op("2", "Other Co", "other-co"),
            )),
            savedSlug = "deleted-slug"
        )
        assertNull(picked)
    }

    @Test
    fun `no companies picks nothing`() = runBlocking {
        val picked = CompanyChoice.pick(OperatorResolution.None, savedSlug = "any-slug")
        assertNull(picked)
    }

    @Test
    fun `an operator summary maps to a company row`() = runBlocking {
        val summary = op("1", "Demo Bus", "demo-bus", "Uganda", "pending")
        val company = summary.toCompany()

        assertEquals("1", company.id)
        assertEquals("Demo Bus", company.name)
        assertEquals("demo-bus", company.slug)
        assertEquals("Uganda", company.country)
        assertEquals("pending", company.status)
    }
}