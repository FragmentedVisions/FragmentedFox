/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.components

import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.fenix.browser.browsingmode.BrowsingMode
import org.mozilla.fenix.components.appstate.AppAction
import org.mozilla.fenix.components.appstate.AppState

@RunWith(AndroidJUnit4::class)
class AppStoreTest {
    private lateinit var appStore: AppStore

    @Before
    fun setup() {
        appStore = AppStore(AppState(mode = BrowsingMode.Normal))
    }

    @Test
    fun `Test toggling the mode in AppStore`() = runTest {
        assertEquals(BrowsingMode.Normal, appStore.state.mode)

        appStore.dispatch(AppAction.BrowsingModeManagerModeChanged(BrowsingMode.Private))
        assertEquals(BrowsingMode.Private, appStore.state.mode)

        appStore.dispatch(AppAction.BrowsingModeManagerModeChanged(BrowsingMode.Normal))
        assertEquals(BrowsingMode.Normal, appStore.state.mode)
    }
}
