/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package mozilla.components.feature.tabs.ext

import mozilla.components.browser.state.state.TabSessionState

/**
 * Check whether this tab has played media before - any media which started playing in this HTML document,
 * irrespective of it's current state (eg: playing, paused, stopped).
 */
fun TabSessionState.hasMediaPlayed(): Boolean {
    return lastMediaAccessState.lastMediaUrl == content.url || lastMediaAccessState.mediaSessionActive
}
