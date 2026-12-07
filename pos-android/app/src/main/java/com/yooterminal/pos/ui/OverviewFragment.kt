package com.yooterminal.pos.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import com.yooterminal.pos.R

/**
 * Overview dashboard showing monthly revenue, tickets sold, and passengers.
 *
 * Displays the current month's summary and pulls data from the server
 * with offline support via cache.
 */
class OverviewFragment : Fragment() {

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View? {
        return inflater.inflate(R.layout.fragment_overview, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        // Data binding and UI logic to be added
    }
}