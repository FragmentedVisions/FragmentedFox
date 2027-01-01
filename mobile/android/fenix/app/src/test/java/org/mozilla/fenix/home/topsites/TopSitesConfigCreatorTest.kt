/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.home.topsites

import io.mockk.every
import io.mockk.mockk
import mozilla.components.feature.top.sites.TopSitesConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.mozilla.fenix.nimbus.FxNimbus
import org.mozilla.fenix.nimbus.HomepageHideFrecentTopSites
import org.mozilla.fenix.utils.Settings
import kotlin.test.assertNotNull

/**
 * Tests the top-level function [getTopSitesConfig] we use to create [TopSitesConfig]
 */
class TopSitesConfigCreatorTest {
    private lateinit var settings: Settings

    @Before
    fun setUp() {
        settings = mockk(relaxed = true)
        every { settings.topSitesMaxLimit } returns 10
    }

    @Test
    fun `WHEN hide top sites flag is not enabled THEN it returns TopSitesConfig with non-null frequencyConfig`() {
        FxNimbus.features.homepageHideFrecentTopSites.withCachedValue(
            HomepageHideFrecentTopSites(
                enabled = false,
            ),
        )

        val topSitesConfig = getTopSitesConfig(settings = settings).invoke()

        assertNotNull(topSitesConfig.frecencyConfig)
    }

    @Test
    fun `WHEN hide top sites flag is enabled THEN it returns TopSitesConfig with null frequencyConfig`() {
        FxNimbus.features.homepageHideFrecentTopSites.withCachedValue(
            HomepageHideFrecentTopSites(enabled = true),
        )

        val topSitesConfig = getTopSitesConfig(settings = settings).invoke()

        assertNull(topSitesConfig.frecencyConfig)
    }

    @Test
    fun `GIVEN a topSitesMaxLimit THEN it returns TopSitesConfig with totalSites = topSitesMaxLimit`() {
        val topSitesMaxLimit = 15
        every { settings.topSitesMaxLimit } returns topSitesMaxLimit

        val topSitesConfig = getTopSitesConfig(settings = settings).invoke()

        assertEquals(topSitesMaxLimit, topSitesConfig.totalSites)
    }
}
