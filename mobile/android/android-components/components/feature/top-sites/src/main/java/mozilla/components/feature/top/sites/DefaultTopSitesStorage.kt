/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package mozilla.components.feature.top.sites

import mozilla.components.browser.storage.sync.PlacesHistoryStorage
import mozilla.components.feature.top.sites.ext.hasUrl
import mozilla.components.feature.top.sites.ext.toTopSite
import mozilla.components.feature.top.sites.facts.emitTopSitesCountFact
import mozilla.components.support.base.log.logger.Logger
import mozilla.components.support.base.observer.Observable
import mozilla.components.support.base.observer.ObserverRegistry

/**
 * Default implementation of [TopSitesStorage].
 *
 * @param pinnedSitesStorage An instance of [PinnedSiteStorage], used for storing pinned sites.
 * @param historyStorage An instance of [PlacesHistoryStorage], used for retrieving top frecent
 * sites from history.
 */
class DefaultTopSitesStorage private constructor(
    private val pinnedSitesStorage: PinnedSiteStorage,
    private val historyStorage: PlacesHistoryStorage,
) : TopSitesStorage, Observable<TopSitesStorage.Observer> by ObserverRegistry() {

    private val logger = Logger("DefaultTopSitesStorage")

    // Cache of the last retrieved top sites
    @Volatile
    var cachedTopSites = listOf<TopSite>()

    companion object {
        /**
         * Creates a [DefaultTopSitesStorage] and optionally initializes it with a list of default top sites.
         *
         * @param pinnedSitesStorage An instance of [PinnedSiteStorage], used for storing pinned sites.
         * @param historyStorage An instance of [PlacesHistoryStorage], used for retrieving top frecent
         * sites from history.
         * @param defaultTopSites A list of [Pair]s (title to URL) representing the default top sites
         * to be added to the storage if they do not already exist.
         * @return A new instance of [DefaultTopSitesStorage].
         */
        suspend operator fun invoke(
            pinnedSitesStorage: PinnedSiteStorage,
            historyStorage: PlacesHistoryStorage,
            defaultTopSites: List<Pair<String, String>>,
        ): DefaultTopSitesStorage {
            val storage = DefaultTopSitesStorage(
                pinnedSitesStorage,
                historyStorage,
            )
            if (defaultTopSites.isNotEmpty()) {
                pinnedSitesStorage.addAllPinnedSites(defaultTopSites, isDefault = true)
            }
            return storage
        }

        /**
         * Creates a [DefaultTopSitesStorage].
         *
         * @param pinnedSitesStorage An instance of [PinnedSiteStorage], used for storing pinned sites.
         * @param historyStorage An instance of [PlacesHistoryStorage], used for retrieving top frecent
         * sites from history.
         * @return A new instance of [DefaultTopSitesStorage].
         */
        operator fun invoke(
            pinnedSitesStorage: PinnedSiteStorage,
            historyStorage: PlacesHistoryStorage,
        ) = DefaultTopSitesStorage(pinnedSitesStorage, historyStorage)
    }

    override suspend fun addTopSite(title: String, url: String, isDefault: Boolean) {
        pinnedSitesStorage.addPinnedSite(title, url, isDefault)
        notifyObservers { onStorageUpdated() }
    }

    override suspend fun addTopSites(topSites: List<Pair<String, String>>, isDefault: Boolean) {
        pinnedSitesStorage.addAllPinnedSites(topSites = topSites, isDefault = isDefault)
        notifyObservers { onStorageUpdated() }
    }

    override suspend fun removeTopSite(topSite: TopSite) {
        if (topSite is TopSite.Default || topSite is TopSite.Pinned) {
            pinnedSitesStorage.removePinnedSite(topSite)
        }

        // Remove the top site from both history and pinned sites storage to avoid having it
        // show up as a frecent site if it is a pinned site.
        historyStorage.deleteVisitsFor(topSite.url)

        notifyObservers { onStorageUpdated() }
    }

    override suspend fun updateTopSite(topSite: TopSite, title: String, url: String) {
        if (topSite is TopSite.Default || topSite is TopSite.Pinned) {
            pinnedSitesStorage.updatePinnedSite(topSite, title, url)
        }

        notifyObservers { onStorageUpdated() }
    }

    override suspend fun getTopSites(
        totalSites: Int,
        frecencyConfig: TopSitesFrecencyConfig?,
    ): List<TopSite> {
        val topSites = ArrayList<TopSite>()
        val pinnedSites = pinnedSitesStorage.getPinnedSites().take(totalSites)
        val numSitesRequired = totalSites - pinnedSites.size

        topSites.addAll(pinnedSites)

        if (frecencyConfig?.frecencyTresholdOption != null && numSitesRequired > 0) {
            // Get 'totalSites' sites for duplicate entries with
            // existing pinned sites
            val frecentSites = historyStorage
                .getTopFrecentSites(totalSites, frecencyConfig.frecencyTresholdOption)
                .map { it.toTopSite() }
                .filter {
                    !pinnedSites.hasUrl(it.url) &&
                        frecencyConfig.frecencyFilter?.invoke(it) ?: true
                }
                .take(numSitesRequired)

            topSites.addAll(frecentSites)
        }

        if (topSites != cachedTopSites) {
            emitTopSitesCountFact(pinnedSites.size)
            cachedTopSites = topSites
        }

        return topSites
    }
}
