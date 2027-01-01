/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.crashes

import androidx.annotation.VisibleForTesting
import androidx.navigation.NavController
import org.mozilla.fenix.browser.BrowserFragmentDirections
import org.mozilla.fenix.components.Components

class CrashReporterController(
    @get:VisibleForTesting internal val sessionId: String,
    @get:VisibleForTesting internal val currentNumberOfTabs: Int,
    @get:VisibleForTesting internal val components: Components,
    @get:VisibleForTesting internal val navController: NavController,
    private val getCurrentNumberOfTabs: () -> Int = { currentNumberOfTabs },
) {

    /**
     * Restore all sessions after a tab content crash.
     */
    fun handleCloseAndRestore() {
        components.useCases.sessionUseCases.crashRecovery.invoke()
    }

    /**
     * Closes the current tab and restores remaining sessions.
     */
    fun handleCloseAndRemove() {
        val numberOfTabsBeforeRemoval = getCurrentNumberOfTabs()
        components.useCases.tabsUseCases.removeTab(sessionId)
        components.useCases.sessionUseCases.crashRecovery.invoke()

        // When the only tab crashed and the user chose to close it we'll navigate to Home.
        if (numberOfTabsBeforeRemoval == 1) {
            navController.navigate(
                BrowserFragmentDirections.actionGlobalHome(),
            )
        }
    }
}
