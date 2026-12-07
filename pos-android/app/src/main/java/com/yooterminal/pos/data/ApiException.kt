package com.yooterminal.pos.data

import java.io.IOException

/**
 * An HTTP-status failure returned by the API, carrying the status code the
 * screen may act on.
 *
 * These are responses, not transport problems: DNS, connect, TLS-handshake and
 * timeout failures surface as raw [IOException]s from OkHttp instead, so a
 * caller that must tell "the server said no" from "no connection" catches both.
 * `message` carries the server's own wording when it sent any; `status` tells a
 * screen whether to retry or back out.
 */
open class ApiException(message: String, val status: Int) : IOException(message)

/** The bearer token was rejected: the session is gone and the app must sign in again. */
class AuthExpiredException : ApiException("Session expired", 401)

/** The server rejected an unauthenticated sign-in attempt. */
class InvalidCredentialsException : ApiException("Invalid email or password", 401)
