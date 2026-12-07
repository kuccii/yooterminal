package com.yooterminal.pos.ui

import android.os.Bundle
import android.view.View
import androidx.fragment.app.Fragment
import com.yooterminal.pos.MainActivity
import com.yooterminal.pos.PosApp
import com.yooterminal.pos.R
import com.yooterminal.pos.databinding.FragmentNoCompanyBinding

/**
 * Shown to a signed-in account that has no company linked: the signed-in
 * email, why the till cannot work, and a sign-out.
 *
 * Signing out clears the session, the saved company and the offline cache —
 * a different operator taking over this device must not inherit anyone's
 * tickets or numbers.
 */
class NoCompanyFragment : Fragment(R.layout.fragment_no_company) {

    private var _binding: FragmentNoCompanyBinding? = null
    private val binding get() = _binding!!

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.emailText.text = (requireActivity().application as PosApp).container.session.email().orEmpty()
        binding.signOutButton.setOnClickListener {
            (requireActivity() as MainActivity).signOut()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
