/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.crashes

import mozilla.components.lib.crash.ui.AbstractCrashListFragment
import org.mozilla.fenix.e2e.SystemInsetsPaddedFragment

/**
 * Fragment showing the list of past local crashes.
 */
class CrashListFragment : AbstractCrashListFragment(), SystemInsetsPaddedFragment
