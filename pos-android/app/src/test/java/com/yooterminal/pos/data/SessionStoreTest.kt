package com.yooterminal.pos.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionStoreTest {

    private class FakeCipher : TokenCipher {
        override fun encrypt(plain: String) = "enc:$plain"
        override fun decrypt(blob: String) = blob.removePrefix("enc:").takeIf { blob.startsWith("enc:") }
    }

    /** A cipher that blows up on read, like a Keystore key an OS upgrade invalidated. */
    private class ThrowingCipher : TokenCipher {
        override fun encrypt(plain: String) = "blob"
        override fun decrypt(blob: String): String? = throw IllegalStateException("bad key")
    }

    /** A store whose reads blow up, like `getString` on a key holding another type. */
    private class ThrowingStore : KeyValueStore {
        override fun get(key: String): String? = throw IllegalStateException("wrong value type")
        override fun put(key: String, value: String) = Unit
        override fun remove(key: String) = Unit
    }

    /** In-memory [KeyValueStore] the test can reach into to corrupt a stored value. */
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
    fun `save then read returns the token and email`() {
        val store = SessionStore(MemoryStore(), FakeCipher())
        store.save("tok", "a@b.c")
        assertEquals("tok", store.token())
        assertEquals("a@b.c", store.email())
    }

    @Test
    fun `clear removes both`() {
        val prefs = MemoryStore()
        val store = SessionStore(prefs, FakeCipher())
        store.save("tok", "a@b.c")
        store.clear()
        assertNull(store.token())
        assertNull(store.email())
        assertTrue(prefs.data.isEmpty())
    }

    @Test
    fun `a corrupt blob yields null instead of throwing`() {
        val prefs = MemoryStore()
        val store = SessionStore(prefs, FakeCipher())
        store.save("tok", "a@b.c")
        prefs.put("session.token", "garbage")
        assertNull(store.token())
    }

    @Test
    fun `a cipher that throws yields null instead of propagating`() {
        val store = SessionStore(MemoryStore(), ThrowingCipher())
        store.save("tok", "a@b.c")
        assertNull(store.token())
    }

    @Test
    fun `a store that throws on read yields null instead of propagating`() {
        val store = SessionStore(ThrowingStore(), FakeCipher())
        assertNull(store.token())
        assertNull(store.email())
    }

    @Test
    fun `saving twice replaces, never appends`() {
        val store = SessionStore(MemoryStore(), FakeCipher())
        store.save("first", "a@b.c")
        store.save("second", "a@b.c")
        assertEquals("second", store.token())
    }

    @Test
    fun `an empty store has no token and no email`() {
        val store = SessionStore(MemoryStore(), FakeCipher())
        assertNull(store.token())
        assertNull(store.email())
    }
}
