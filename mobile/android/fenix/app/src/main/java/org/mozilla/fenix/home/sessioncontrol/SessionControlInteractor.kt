/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.home.sessioncontrol

import org.mozilla.fenix.browser.browsingmode.BrowsingMode
import org.mozilla.fenix.home.interactor.HomepageInteractor
import org.mozilla.fenix.home.logo.TrackingProtectionController
import org.mozilla.fenix.home.privatebrowsing.controller.PrivateBrowsingController
import org.mozilla.fenix.home.search.HomeSearchController
import org.mozilla.fenix.home.toolbar.ToolbarController

/**
 * Interface for tracking protection related actions on the homepage.
 */
interface TrackingProtectionInteractor {
    /**
     * Invoked when the privacy report card is tapped.
     */
    fun onPrivacyReportTapped()
}

/**
 * Interactor for the Home screen.
 */
class SessionControlInteractor(
    private val privateBrowsingController: PrivateBrowsingController,
    private val toolbarController: ToolbarController,
    private val homeSearchController: HomeSearchController,
    private val trackingProtectionController: TrackingProtectionController,
) : HomepageInteractor {

    override fun onLearnMoreClicked() {
        privateBrowsingController.handleLearnMoreClicked()
    }

    override fun onPrivateModeButtonClicked(newMode: BrowsingMode) {
        privateBrowsingController.handlePrivateModeButtonClicked(newMode)
    }

    override fun onNavigateSearch() {
        toolbarController.handleNavigateSearch()
    }

    override fun onHomeContentFocusedWhileSearchIsActive() {
        homeSearchController.handleHomeContentFocusedWhileSearchIsActive()
    }

    override fun onPrivacyReportTapped() {
        trackingProtectionController.handleProtectionStatusPillClicked()
    }
}
