package com.yooterminal.pos.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CompanyStoreTest {

    private class MemoryStore : KeyValueStore {
        val data = mutableMapOf<String, String>()
        override fun get(key: String): String? = data[key]
        override fun put(key: String, value: String) {
            data[key] = value
        }
        override fun remove(key: String) {
            data.remove(key)
        }
    }

    @Test
    fun `company survives a store round trip`() {
        val store = MemoryStore()
        val companyStore = CompanyStore(store)
        val company = Company(
            id = "comp-1",
            name = "Kigali Coach",
            slug = "kigali-coach",
            country = "Rwanda",
            status = "approved"
        )
        companyStore.save(company)
        val loaded = companyStore.current()
        assertEquals("comp-1", loaded?.id)
        assertEquals("Kigali Coach", loaded?.name)
        assertEquals("kigali-coach", loaded?.slug)
        assertEquals("Rwanda", loaded?.country)
        assertEquals("approved", loaded?.status)
    }

    @Test
    fun `a store with nothing saved reports no company`() {
        val store = MemoryStore()
        val companyStore = CompanyStore(store)
        assertNull(companyStore.current())
    }

    @Test
    fun `clear forgets the company`() {
        val store = MemoryStore()
        val companyStore = CompanyStore(store)
        companyStore.save(
            Company(
                id = "comp-1",
                name = "Test Company",
                slug = "test-company",
                country = "Uganda",
                status = "pending"
            )
        )
        companyStore.clear()
        assertNull(companyStore.current())
    }

    @Test
    fun `loading an invalid JSON returns null`() {
        val store = MemoryStore()
        store.put(CompanyStore.KEY, "not valid json{")
        val companyStore = CompanyStore(store)
        assertNull(companyStore.current())
    }

    @Test
    fun `loading a JSON with missing fields returns null`() {
        val store = MemoryStore()
        store.put(
            CompanyStore.KEY,
            """{"id":"comp-1","name":"Test"}"""
        )
        val companyStore = CompanyStore(store)
        assertNull(companyStore.current())
    }
}