/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.crashes

import androidx.navigation.NavController
import io.mockk.Called
import io.mockk.mockk
import io.mockk.verify
import org.junit.Test
import org.mozilla.fenix.browser.BrowserFragmentDirections
import org.mozilla.fenix.components.Components

class CrashReporterControllerTest {

    private val sessionId = "testId"
    private val components: Components = mockk(relaxed = true)
    private val navController: NavController = mockk(relaxed = true)
    private var controller = CrashReporterController(sessionId, 2, components, navController)

    @Test
    fun `WHEN user restores tab THEN recover tabs`() {
        controller.handleCloseAndRestore()

        verify { components.useCases.sessionUseCases.crashRecovery.invoke() }
    }

    @Test
    fun `WHEN user closes the tab THEN remove the current tab and recover others`() {
        controller.handleCloseAndRemove()

        verify { components.useCases.tabsUseCases.removeTab(sessionId) }
        verify { components.useCases.sessionUseCases.crashRecovery.invoke() }
    }

    @Test
    fun `WHEN user closes the only open tab THEN navigate to Home`() {
        controller = CrashReporterController(sessionId, 1, components, navController)

        controller.handleCloseAndRemove()

        verify { navController.navigate(BrowserFragmentDirections.actionGlobalHome()) }
    }

    @Test
    fun `WHEN user closes one of multiple open tabs THEN don't use navigation`() {
        controller = CrashReporterController(sessionId, 2, components, navController)

        controller.handleCloseAndRemove()

        verify { navController wasNot Called }
    }
}
