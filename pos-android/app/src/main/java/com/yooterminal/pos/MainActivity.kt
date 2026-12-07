package com.yooterminal.pos

import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import androidx.fragment.app.commit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.yooterminal.pos.auth.CompanyChoice
import com.yooterminal.pos.auth.OperatorResolution
import com.yooterminal.pos.auth.OperatorSummary
import com.yooterminal.pos.auth.toCompany
import com.yooterminal.pos.data.AuthEvents
import com.yooterminal.pos.databinding.ActivityMainBinding
import com.yooterminal.pos.ui.NoCompanyFragment
import com.yooterminal.pos.ui.OverviewFragment
import com.yooterminal.pos.ui.PlaceholderFragment
import com.yooterminal.pos.ui.SignInFragment
import com.yooterminal.pos.ui.nav.Destination
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val container get() = (application as PosApp).container

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // The expiry signal has no replay: a collector attached after the 401
        // never sees it. Attaching here, before any request can fly, is what
        // makes "sign out on 401" dependable — and because this is the only
        // place that navigates on expiry, a burst of failed calls cannot loop.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                AuthEvents.expired.collect { onSessionExpired() }
            }
        }

        binding.bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_sell -> { openDestination(Destination.SELL); true }
                R.id.nav_overview -> { openDestination(Destination.OVERVIEW); true }
                R.id.nav_tickets -> { openDestination(Destination.TICKETS); true }
                R.id.nav_validate -> { openDestination(Destination.VALIDATE); true }
                R.id.nav_more -> { showMoreMenu(); true }
                else -> false
            }
        }

        route()
    }

    /**
     * Start-up routing: no token means the till has never signed in here, so
     * it opens on sign-in; a token with a saved company goes straight to
     * Overview; a token with no company re-opens sign-in (prefilled) so the
     * operator re-resolves their company rather than landing on a blank
     * dashboard.
     */
    private fun route() {
        val hasToken = container.session.token() != null
        if (hasToken && container.company.current() != null) {
            enterApp()
        } else {
            enterSignIn(expiry = false)
        }
    }

    /** Called by [SignInFragment] after credentials succeeded. */
    fun onSignInSuccess(resolution: OperatorResolution) {
        when (resolution) {
            is OperatorResolution.None -> showNoCompany()
            is OperatorResolution.One -> openOverview(resolution.operator)
            is OperatorResolution.Many -> {
                val picked = CompanyChoice.pick(resolution, container.company.current()?.slug)
                if (picked != null) {
                    openOverview(picked)
                } else {
                    showCompanyPicker(resolution.operators)
                }
            }
        }
    }

    /**
     * Signing out clears everything the next operator must not inherit:
     * the session, the saved company, and the offline cache.
     */
    fun signOut() {
        container.session.clear()
        container.company.clear()
        clearCache()
        enterSignIn(expiry = false)
    }

    /**
     * A 401 already wiped the session token in the API client; this finishes
     * the job — company and cache — and brings the operator back to sign-in
     * with the reason.
     */
    private fun onSessionExpired() {
        container.company.clear()
        clearCache()
        updateToolbarTitle()
        enterSignIn(expiry = true)
    }

    private fun clearCache() {
        lifecycleScope.launch { container.cache.clear() }
    }

    private fun showNoCompany() {
        // A stale saved company would be wrong for an account that owns none.
        container.company.clear()
        setChromeVisible(false)
        updateToolbarTitle()
        replaceFragment(NoCompanyFragment(), "no_company")
    }

    private fun openOverview(operator: OperatorSummary) {
        container.company.save(operator.toCompany())
        enterApp()
        openDestination(Destination.OVERVIEW)
    }

    /**
     * More than one company and no resumption: ask which till this is.
     * Dismissing leaves the operator on the sign-in screen (the company is
     * not saved, so the next sign-in re-opens the picker) — never a blank
     * dashboard.
     */
    private fun showCompanyPicker(operators: List<OperatorSummary>) {
        val names = operators.map { it.name }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle(R.string.choose_company_title)
            .setItems(names) { _, which -> openOverview(operators[which]) }
            .setNegativeButton(R.string.company_picker_cancel, null)
            .show()
    }

    private fun enterApp() {
        setChromeVisible(true)
        updateToolbarTitle()
    }

    private fun enterSignIn(expiry: Boolean) {
        setChromeVisible(false)
        updateToolbarTitle()
        replaceFragment(
            SignInFragment.newInstance(
                message = if (expiry) getString(R.string.error_session_expired) else null,
            ),
            "sign_in",
        )
    }

    private fun setChromeVisible(visible: Boolean) {
        val visibility = if (visible) View.VISIBLE else View.GONE
        binding.toolbar.visibility = visibility
        binding.bottomNav.visibility = visibility
    }

    private fun updateToolbarTitle() {
        val company = container.company.current()
        binding.toolbar.title = if (company == null) {
            getString(R.string.app_name)
        } else if (company.status == OperatorSummary.PENDING) {
            getString(R.string.toolbar_company_pending, company.name)
        } else {
            company.name
        }
    }

    private fun openDestination(dest: Destination) {
        val fragment = when (dest) {
            Destination.OVERVIEW -> OverviewFragment()
            else -> PlaceholderFragment.newInstance(
                title = dest.title,
                message = "Coming soon",
            )
        }
        replaceFragment(fragment, dest.id)
    }

    private fun showMoreMenu() {
        // TODO: Tasks 13-15 will implement the real more menu
        openDestination(Destination.TIMETABLE)
    }

    private fun replaceFragment(fragment: Fragment, tag: String) {
        supportFragmentManager.commit {
            replace(R.id.fragment_container, fragment, tag)
        }
    }
}
