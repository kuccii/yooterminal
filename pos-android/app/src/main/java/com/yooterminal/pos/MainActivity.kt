package com.yooterminal.pos

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import com.yooterminal.pos.databinding.ActivityMainBinding
import com.yooterminal.pos.ui.PlaceholderFragment
import com.yooterminal.pos.ui.nav.Destinations
import com.yooterminal.pos.ui.nav.Destination

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Set up the toolbar with the company name
        val company = (application as PosApp).container.company.current()
        binding.toolbar.setTitle(company?.name ?: getString(R.string.app_name))

        // Set up bottom navigation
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

        // Restore the selected destination or default to overview
        val hasToken = (application as PosApp).container.session.token() != null
        if (!hasToken) {
            openDestination(Destination.SELL)
        } else {
            openDestination(Destination.OVERVIEW)
        }
    }

    private fun openDestination(dest: Destination) {
        val fragment = PlaceholderFragment.newInstance(
            title = dest.title,
            message = "Coming soon",
        )
        replaceFragment(fragment, dest.id)
    }

    private fun showMoreMenu() {
        // TODO: Tasks 11-15 will implement the real more menu
        openDestination(Destination.TIMETABLE)
    }

    private fun replaceFragment(fragment: Fragment, tag: String) {
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragment_container, fragment, tag)
            .commit()
    }
}