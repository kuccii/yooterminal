package com.yooterminal.pos.data

import java.io.IOException

/**
 * An HTTP response the caller must handle, carrying the status code the screen
 * may act on.
 *
 * Every failure the UI can show lands here (or in one of its subclasses), so a
 * caller reads `message` for the server's own wording and `status` to decide
 * whether to retry or back out.
 */
open class ApiException(message: String, val status: Int) : IOException(message)

/** The bearer token was rejected: the session is gone and the app must sign in again. */
class AuthExpiredException : ApiException("Session expired", 401)

/** The server rejected an unauthenticated sign-in attempt. */
class InvalidCredentialsException : ApiException("Invalid email or password", 401)
