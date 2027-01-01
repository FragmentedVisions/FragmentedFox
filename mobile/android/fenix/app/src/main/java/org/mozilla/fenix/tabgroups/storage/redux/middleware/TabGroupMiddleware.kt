/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.tabgroups.storage.redux.middleware

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import mozilla.components.browser.state.action.BrowserAction
import mozilla.components.browser.state.action.TabListAction
import mozilla.components.browser.state.state.BrowserState
import mozilla.components.lib.state.Middleware
import mozilla.components.lib.state.Store
import mozilla.components.support.base.log.logger.Logger
import org.mozilla.fenix.tabgroups.storage.repository.TabGroupRepository

/**
 * Processes [TabListAction]s to keep [TabGroupRepository] synced with [BrowserState].
 *
 * @param tabGroupRepository [TabGroupRepository] used to invoke tab group storage side effects.
 * @param scope [CoroutineScope] used to execute tab group storage side effects.
 */
class TabGroupMiddleware(
    private val tabGroupRepository: TabGroupRepository,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) : Middleware<BrowserState, BrowserAction> {
    private val logger = Logger("TabGroupMiddleware")

    override fun invoke(
        store: Store<BrowserState, BrowserAction>,
        next: (BrowserAction) -> Unit,
        action: BrowserAction,
    ) {
        next(action)

        when (action) {
            is TabListAction -> processAction(action)
            else -> {}
        }
    }

    internal fun processAction(action: TabListAction) {
        when (action) {
            TabListAction.RemoveAllNormalTabsAction -> {
                launchSafe { tabGroupRepository.closeAllTabGroups() }
            }
            is TabListAction.RemoveAllTabsAction -> {
                launchSafe {
                    if (action.recoverable) {
                        tabGroupRepository.closeAllTabGroups()
                    } else {
                        tabGroupRepository.deleteAllTabGroupData()
                    }
                }
            }
            is TabListAction.RemoveTabAction -> {
                launchSafe {
                    tabGroupRepository.deleteTabGroupAssignmentById(tabId = action.tabId)
                    tabGroupRepository.deleteEmptyOpenTabGroups()
                }
            }
            is TabListAction.RemoveTabsAction -> {
                launchSafe {
                    tabGroupRepository.deleteTabGroupAssignmentsById(tabIds = action.tabIds)
                    tabGroupRepository.deleteEmptyOpenTabGroups()
                }
            }

            is TabListAction.AddMultipleTabsAction,
            is TabListAction.AddTabAction,
            is TabListAction.MoveTabsAction,
            is TabListAction.RestoreAction,
            is TabListAction.SelectTabAction,
            is TabListAction.RemoveAllPrivateTabsAction, // Tab groups are not supported in Private browsing
                -> {} // no-op
        }
    }

    private fun launchSafe(block: suspend () -> Unit) {
        scope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.error("Tab group storage operation failed", e)
            }
        }
    }
}
