/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.home.fake

import org.mozilla.fenix.browser.browsingmode.BrowsingMode
import org.mozilla.fenix.home.interactor.HomepageInteractor
import org.mozilla.fenix.home.privatebrowsing.interactor.PrivateBrowsingInteractor
import org.mozilla.fenix.home.search.HomeSearchInteractor

/**
 * Utils for building fake data objects for use with compose previews.
 */
internal object FakeHomepagePreview {
    val homepageInteractor: HomepageInteractor
        get() = object :
            HomepageInteractor,
            PrivateBrowsingInteractor by privateBrowsingInteractor,
            HomeSearchInteractor by homeSearchInteractor {
            override fun onNavigateSearch() { /* no op */ }

            override fun onPrivacyReportTapped() { /* no op */ }
        }

    internal val privateBrowsingInteractor
        get() = object : PrivateBrowsingInteractor {
            override fun onLearnMoreClicked() { /* no op */ }

            override fun onPrivateModeButtonClicked(newMode: BrowsingMode) { /* no op */ }
        }

    internal val homeSearchInteractor: HomeSearchInteractor
        get() = object : HomeSearchInteractor {
            override fun onHomeContentFocusedWhileSearchIsActive() { /* no op */ }
        }
}
