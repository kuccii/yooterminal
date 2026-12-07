package com.yooterminal.pos.auth

import com.yooterminal.pos.data.ApiException
import com.yooterminal.pos.data.InvalidCredentialsException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.IOException

/** Everything the sign-in screen needs to draw, and nothing it must catch. */
sealed interface SignInState {
    data object Idle : SignInState
    data object Loading : SignInState
    data class Error(val message: String) : SignInState
    data class SignedIn(val resolution: OperatorResolution) : SignInState
}

/**
 * Drives one sign-in: credentials in, [SignInState] out, never an exception.
 *
 * Deliberately a plain class rather than an `androidx.lifecycle.ViewModel` so the
 * whole flow runs in a JVM unit test; the screen owns the lifetime by handing in
 * the same scope its other work runs in. Failures are translated here because the
 * fragment should not know that [InvalidCredentialsException] *is* an [IOException]:
 * a rejected password and a dead network look completely different to an operator
 * standing at a till.
 */
class SignInViewModel(
    private val auth: AuthApi,
    private val operators: OperatorRepository,
    private val scope: CoroutineScope,
) {

    private val _state = MutableStateFlow<SignInState>(SignInState.Idle)
    val state: StateFlow<SignInState> = _state.asStateFlow()

    /** Starts a sign-in; a second tap while one is in flight is ignored. */
    fun signIn(email: String, password: String) {
        if (_state.value == SignInState.Loading) return
        _state.value = SignInState.Loading

        scope.launch {
            _state.value = try {
                val result = auth.signIn(email, password)
                SignInState.SignedIn(operators.resolve(result.email))
            } catch (e: CancellationException) {
                throw e
            } catch (e: InvalidCredentialsException) {
                SignInState.Error(INVALID_CREDENTIALS)
            } catch (e: ApiException) {
                // The server answered and said no (400/429/5xx): it is reachable, so
                // "check the network" would send the operator hunting for a problem
                // that is not there. Show the server's own wording instead.
                SignInState.Error(e.message ?: REQUEST_FAILED)
            } catch (e: IOException) {
                // Reaching this branch means no response arrived at all.
                SignInState.Error(NO_CONNECTION)
            } catch (e: Exception) {
                // Anything else is the server's own wording (or at worst its class
                // name), still shown on the screen rather than thrown at the fragment.
                SignInState.Error(e.message ?: e::class.java.simpleName)
            }
        }
    }

    private companion object {

        const val INVALID_CREDENTIALS = "Invalid email or password"

        const val NO_CONNECTION = "No connection. Check the network and retry."

        const val REQUEST_FAILED = "Request failed"
    }
}
