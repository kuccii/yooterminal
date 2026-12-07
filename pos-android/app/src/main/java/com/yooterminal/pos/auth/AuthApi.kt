package com.yooterminal.pos.auth

import com.squareup.moshi.Types
import com.yooterminal.pos.data.ApiClient
import com.yooterminal.pos.data.Json
import com.yooterminal.pos.data.SessionStore
import java.lang.reflect.Type

/**
 * One successful sign-in: the bearer token plus the account the server named.
 *
 * [email] is the server's own address for the account, not necessarily what the
 * operator typed, and is what the app resolves the company from.
 */
data class SignInResult(val token: String, val email: String, val name: String)

/**
 * Email/password sign-in against Better Auth, and the one place a session begins.
 *
 * The POST goes through [ApiClient.postUnauthenticated], so the bearer token of a
 * previous session is never sent along: a 401 here means bad credentials, not an
 * expired session, and [ApiClient] turns it into `InvalidCredentialsException`
 * before anything is stored. The token lands in [SessionStore] only after the
 * response has been read successfully; the password is never stored or logged.
 */
class AuthApi(
    private val client: ApiClient,
    private val session: SessionStore,
) {

    suspend fun signIn(email: String, password: String): SignInResult {
        val body = client.postUnauthenticated(
            SIGN_IN_PATH,
            Json.encode(linkedMapOf("email" to email, "password" to password)),
        )

        val response: Map<String, Any?> =
            if (body.isBlank()) emptyMap() else Json.decode(ENVELOPE_TYPE, body)
        val token = response.string("token")
            ?: throw IllegalStateException("Sign-in response is missing the token")
        val user = response["user"] as? Map<*, *> ?: emptyMap<Any?, Any?>()

        // The server's `user.email` is authoritative; a body without one still ends
        // with a usable session keyed by the address that was just accepted.
        val result = SignInResult(
            token = token,
            email = (user["email"] as? String)?.takeIf { it.isNotBlank() } ?: email,
            name = (user["name"] as? String).orEmpty(),
        )
        session.save(result.token, result.email)
        return result
    }

    private fun Map<String, Any?>.string(key: String): String? =
        (this[key] as? String)?.takeIf { it.isNotBlank() }

    private companion object {

        const val SIGN_IN_PATH = "/api/auth/sign-in/email"

        val ENVELOPE_TYPE: Type =
            Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
    }
}
