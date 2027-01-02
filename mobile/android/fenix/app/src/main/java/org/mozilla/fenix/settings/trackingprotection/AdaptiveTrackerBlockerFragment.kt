/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.settings.trackingprotection

import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.fragment.app.Fragment
import androidx.fragment.compose.content
import org.mozilla.fenix.R
import org.mozilla.fenix.e2e.SystemInsetsPaddedFragment
import org.mozilla.fenix.ext.requireComponents
import org.mozilla.fenix.ext.showToolbar
import org.mozilla.fenix.theme.FirefoxTheme

/**
 * Fragment hosting settings and learned rules for the local adaptive tracker blocker.
 */
internal class AdaptiveTrackerBlockerFragment : Fragment(), SystemInsetsPaddedFragment {

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ) = content {
        val blocker = requireComponents.core.adaptiveTrackerBlocker
        val state by blocker.state.collectAsState()

        FirefoxTheme {
            AdaptiveTrackerBlockerScreen(
                state = state,
                onEnabledChange = blocker::setEnabled,
                onLearningEnabledChange = blocker::setLearningEnabled,
                onStrictModeChange = blocker::setStrictMode,
                onSetOverride = blocker::setUserOverride,
                onRemoveOverride = blocker::removeUserOverride,
                onRemoveSiteException = { host -> blocker.setSiteException(host, excepted = false) },
                onResetLearned = blocker::resetLearnedTrackers,
            )
        }
    }

    override fun onResume() {
        super.onResume()
        showToolbar(getString(R.string.adaptive_tracker_title))
    }
}
