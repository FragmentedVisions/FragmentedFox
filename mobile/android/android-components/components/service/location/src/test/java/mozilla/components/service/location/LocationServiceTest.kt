/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package mozilla.components.service.location

import junit.framework.TestCase.assertEquals
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Test

class LocationServiceTest {
    @Test
    fun `default implementation returns XX region`() {
        runTest(StandardTestDispatcher()) {
            val expected = LocationService.Region("XX", "None")
            assertEquals(expected, LocationService.default().fetchRegion(false))
            assertEquals(expected, LocationService.default().fetchRegion(true))
        }
    }
}
