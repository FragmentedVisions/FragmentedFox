/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package mozilla.components.feature.recentlyclosed

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import mozilla.components.browser.state.action.BrowserAction
import mozilla.components.browser.state.action.InitAction
import mozilla.components.browser.state.action.RecentlyClosedAction
import mozilla.components.browser.state.action.TabListAction
import mozilla.components.browser.state.action.UndoAction
import mozilla.components.browser.state.state.BrowserState
import mozilla.components.browser.state.state.TabSessionState
import mozilla.components.browser.state.state.recover.RecoverableTab
import mozilla.components.browser.state.state.recover.TabState
import mozilla.components.lib.state.Middleware
import mozilla.components.lib.state.Store
import mozilla.components.support.base.log.logger.Logger

/**
 * [Middleware] implementation for handling [RecentlyClosedAction]s and syncing the closed tabs in
 * [BrowserState.closedTabs] with the [RecentlyClosedTabsStorage].
 */
class RecentlyClosedMiddleware(
    private val storage: Lazy<Storage>,
    private val maxSavedTabs: Int,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) : Middleware<BrowserState, BrowserAction> {
    private val logger = Logger("RecentlyClosedMiddleware")
    private val storageMutex = Mutex()
    private var clearedUndoTag: String? = null

    override fun invoke(
        store: Store<BrowserState, BrowserAction>,
        next: (BrowserAction) -> Unit,
        action: BrowserAction,
    ) {
        when (action) {
            is UndoAction.ClearRecoverableTabs -> {
                if (action.tag == store.state.undoHistory.tag) {
                    if (action.tag == clearedUndoTag) {
                        clearedUndoTag = null
                    } else {
                        // If the user has removed tabs and not invoked "undo" then let's save all non
                        // private tabs.
                        val nonPrivateTabs = store.state.undoHistory.tabs.filter { tab -> !tab.state.private }
                        if (nonPrivateTabs.isNotEmpty()) {
                            store.dispatch(
                                RecentlyClosedAction.AddClosedTabsAction(nonPrivateTabs),
                            )
                        }
                    }
                }
            }
            is UndoAction.AddRecoverableTabs -> {
                if (store.state.undoHistory.tabs.isNotEmpty()) {
                    if (store.state.undoHistory.tag == clearedUndoTag) {
                        clearedUndoTag = null
                    } else {
                        // If new tabs get added to the undo history and there were some previously
                        // then add them to the list of closed tabs now since they will never go through
                        // the clear call above.
                        val nonPrivateTabs = store.state.undoHistory.tabs.filter { tab -> !tab.state.private }
                        if (nonPrivateTabs.isNotEmpty()) {
                            store.dispatch(
                                RecentlyClosedAction.AddClosedTabsAction(nonPrivateTabs),
                            )
                        }
                    }
                }
            }
            is TabListAction.RemoveAllTabsAction -> {
                if (!action.recoverable && store.state.undoHistory.tag.isNotEmpty()) {
                    clearedUndoTag = store.state.undoHistory.tag
                }
            }
            is RecentlyClosedAction.AddClosedTabsAction -> {
                val nonPrivateTabs = action.tabs.filter { !it.state.private }
                if (nonPrivateTabs.isNotEmpty()) {
                    addTabsToStorage(nonPrivateTabs)
                }
            }
            is RecentlyClosedAction.RemoveAllClosedTabAction -> {
                if (store.state.undoHistory.tag.isNotEmpty()) {
                    clearedUndoTag = store.state.undoHistory.tag
                }
                removeAllTabs()
            }
            is RecentlyClosedAction.RemoveClosedTabAction -> {
                removeTab(action)
            }
            is InitAction -> {
                initializeRecentlyClosed(store)
            }
            else -> {
                // no-op
            }
        }

        next(action)

        pruneTabs(store)
    }

    private fun pruneTabs(store: Store<BrowserState, BrowserAction>) {
        if (store.state.closedTabs.size > maxSavedTabs) {
            store.dispatch(RecentlyClosedAction.PruneClosedTabsAction(maxSavedTabs))
        }
    }

    private fun initializeRecentlyClosed(
        store: Store<BrowserState, BrowserAction>,
    ) = scope.launch {
        storage.value.getTabs().collect { tabs ->
            store.dispatch(RecentlyClosedAction.ReplaceTabsAction(tabs))
        }
    }

    private fun addTabsToStorage(
        tabList: List<RecoverableTab>,
    ) = scope.launch {
        storageMutex.withLock {
            try {
                storage.value.addTabsToCollectionWithMax(
                    tabList,
                    maxSavedTabs,
                )
            } catch (e: Exception) {
                logger.error("Failed to save recently closed tabs", e)
            }
        }
    }

    private fun removeTab(
        action: RecentlyClosedAction.RemoveClosedTabAction,
    ) = scope.launch {
        storageMutex.withLock {
            try {
                storage.value.removeTab(action.tab)
            } catch (e: Exception) {
                logger.error("Failed to remove recently closed tab", e)
            }
        }
    }

    private fun removeAllTabs() = scope.launch {
        storageMutex.withLock {
            try {
                storage.value.removeAllTabs()
            } catch (e: Exception) {
                logger.error("Failed to remove all recently closed tabs", e)
            }
        }
    }

    /**
     * Interface for a storage saving snapshots of recently closed tabs / sessions.
     */
    interface Storage {
        /**
         * Returns an observable list of recently closed tabs as List of [RecoverableTab]s.
         */
        suspend fun getTabs(): Flow<List<TabState>>

        /**
         * Removes the given saved [RecoverableTab].
         */
        suspend fun removeTab(recentlyClosedTab: TabState)

        /**
         * Removes all saved [RecoverableTab]s.
         */
        suspend fun removeAllTabs()

        /**
         * Adds up to [maxTabs] [TabSessionState]s to storage, and then prunes storage to keep only
         * the newest [maxTabs].
         */
        suspend fun addTabsToCollectionWithMax(tabs: List<RecoverableTab>, maxTabs: Int)
    }
}
