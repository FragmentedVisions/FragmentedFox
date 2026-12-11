/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package mozilla.components.feature.tabs.ext

import mozilla.components.browser.state.state.BrowserState
import mozilla.components.browser.state.state.TabPartition
import mozilla.components.feature.tabs.TabPartitionKeys.TAB_GROUPS

/**
 * Returns the [TabPartition] associated with [TAB_GROUPS].
 */
fun BrowserState.tabGroupsPartition(): TabPartition? = this.tabPartitions[TAB_GROUPS]
