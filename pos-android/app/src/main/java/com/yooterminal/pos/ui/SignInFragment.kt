package com.yooterminal.pos.ui

import android.os.Bundle
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.yooterminal.pos.BuildConfig
import com.yooterminal.pos.MainActivity
import com.yooterminal.pos.PosApp
import com.yooterminal.pos.R
import com.yooterminal.pos.auth.SignInState
import com.yooterminal.pos.auth.SignInViewModel
import com.yooterminal.pos.databinding.FragmentSignInBinding
import kotlinx.coroutines.launch

/**
 * Sign-in screen: email prefilled from the stored session, password, a version
 * label, inline error, and a keyboard action on password that submits.
 *
 * The result is not handled here — [MainActivity.onSignInSuccess] owns the
 * follow-up routing (company pick, no-company screen, Overview), so the
 * sign-in screen stays free of navigation knowledge.
 */
class SignInFragment : Fragment(R.layout.fragment_sign_in) {

    private var _binding: FragmentSignInBinding? = null
    private val binding get() = _binding!!

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val container = (requireActivity().application as PosApp).container
        val viewModel = SignInViewModel(container.authApi, container.operators, lifecycleScope)

        binding.versionLabel.text =
            getString(R.string.version_label_placeholder, BuildConfig.VERSION_NAME)
        binding.emailInput.setText(container.session.email().orEmpty())
        arguments?.getString(ARG_MESSAGE)?.let { showError(it) }

        // The keyboard "done" on the password field submits, so an operator at a
        // till never has to reach for the button with the keyboard up.
        binding.passwordInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                attemptSignIn(viewModel)
                true
            } else {
                false
            }
        }
        binding.signInButton.setOnClickListener { attemptSignIn(viewModel) }

        lifecycleScope.launch {
            viewModel.state.collect { state ->
                when (state) {
                    is SignInState.Loading -> setLoading(true)
                    is SignInState.Idle -> setLoading(false)
                    is SignInState.Error -> {
                        setLoading(false)
                        showError(state.message)
                    }
                    is SignInState.SignedIn ->
                        (requireActivity() as MainActivity).onSignInSuccess(state.resolution)
                }
            }
        }
    }

    private fun attemptSignIn(viewModel: SignInViewModel) {
        val email = binding.emailInput.text?.toString().orEmpty().trim()
        val password = binding.passwordInput.text?.toString().orEmpty()
        if (email.isEmpty() || password.isEmpty()) {
            showError(getString(R.string.error_invalid_credentials))
            return
        }
        viewModel.signIn(email, password)
    }

    private fun setLoading(loading: Boolean) {
        binding.signInButton.isEnabled = !loading
        binding.signInButton.visibility = if (loading) View.GONE else View.VISIBLE
        binding.progress.visibility = if (loading) View.VISIBLE else View.GONE
        binding.emailInput.isEnabled = !loading
        binding.passwordInput.isEnabled = !loading
    }

    private fun showError(message: String) {
        binding.errorText.text = message
        binding.errorText.visibility = View.VISIBLE
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        const val ARG_MESSAGE = "message"

        /** [message] is optional context such as the session-expiry notice. */
        fun newInstance(message: String? = null): SignInFragment = SignInFragment().apply {
            if (message != null) {
                arguments = Bundle().apply { putString(ARG_MESSAGE, message) }
            }
        }
    }
}
