/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.home.topsites

import androidx.core.net.toUri
import mozilla.components.concept.storage.FrecencyThresholdOption
import mozilla.components.feature.top.sites.TopSitesConfig
import mozilla.components.feature.top.sites.TopSitesFeature
import mozilla.components.feature.top.sites.TopSitesFrecencyConfig
import org.mozilla.fenix.ext.containsQueryParameters
import org.mozilla.fenix.home.HomeFragment
import org.mozilla.fenix.nimbus.FxNimbus
import org.mozilla.fenix.utils.Settings

/**
 * Top level function that creates [TopSitesConfig] for Fenix based on information from the [Settings].
 *
 * This is meant to be used with the [TopSitesFeature] and it exists instead of the lambda which
 * holds an implicit reference to the [HomeFragment].
 */
internal fun getTopSitesConfig(
    settings: Settings,
): () -> TopSitesConfig {
    return {
        TopSitesConfig(
            totalSites = settings.topSitesMaxLimit,
            frecencyConfig = if (FxNimbus.features.homepageHideFrecentTopSites.value().enabled) {
                null
            } else {
                TopSitesFrecencyConfig(
                    frecencyTresholdOption = FrecencyThresholdOption.SKIP_ONE_TIME_PAGES,
                ) { !it.url.toUri().containsQueryParameters(settings.frecencyFilterQuery) }
            },
        )
    }
}
