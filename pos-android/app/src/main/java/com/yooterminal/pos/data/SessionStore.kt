package com.yooterminal.pos.data

/**
 * The signed-in operator session.
 *
 * The bearer token is only ever persisted through [TokenCipher] (an Android
 * Keystore key on device); the email is stored as plain text because it is shown
 * in the UI and is not a credential. No password is kept.
 *
 * Reads never throw: an undecryptable blob — a corrupt value, or a key lost to a
 * factory reset — reads as "signed out" so the app falls back to the login screen
 * instead of crashing the till.
 */
class SessionStore(
    private val prefs: KeyValueStore,
    private val cipher: TokenCipher,
) {

    fun token(): String? {
        val blob = prefs.get(TOKEN_KEY) ?: return null
        return runCatching { cipher.decrypt(blob) }.getOrNull()?.takeIf { it.isNotEmpty() }
    }

    fun email(): String? = prefs.get(EMAIL_KEY)?.takeIf { it.isNotBlank() }

    fun save(token: String, email: String) {
        // Encrypt before writing anything, so a cipher failure leaves no half session.
        val blob = cipher.encrypt(token)
        prefs.put(TOKEN_KEY, blob)
        prefs.put(EMAIL_KEY, email)
    }

    fun clear() {
        prefs.remove(TOKEN_KEY)
        prefs.remove(EMAIL_KEY)
    }

    private companion object {
        const val TOKEN_KEY = "session.token"
        const val EMAIL_KEY = "session.email"
    }
}
