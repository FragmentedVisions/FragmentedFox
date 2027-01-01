/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.settings

import android.annotation.SuppressLint
import android.os.Bundle
import android.view.View
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.PreferenceScreen
import androidx.recyclerview.widget.RecyclerView
import org.mozilla.fenix.e2e.SystemInsetsPaddedFragment

/**
 * Base [PreferenceFragmentCompat] that renders preferences in grouped rounded cards
 * matching the main Settings screen.
 */
abstract class SettingsCardPreferenceFragment :
    PreferenceFragmentCompat(),
    SystemInsetsPaddedFragment {

    protected open val cardExcludedKeys: Set<String> = emptySet()
    protected open val cardTopPaddingDp: Int = 12
    protected open val attachNavigationChevrons: Boolean = false
    protected open val chevronPreferenceKeys: Set<String>? = null

    @SuppressLint("RestrictedApi")
    override fun onCreateAdapter(preferenceScreen: PreferenceScreen): RecyclerView.Adapter<*> {
        prepareSettingsCardPreferences(
            excludedKeys = cardExcludedKeys,
            attachChevrons = attachNavigationChevrons,
            chevronKeys = chevronPreferenceKeys,
        )
        return SettingsCardPreferenceAdapter(preferenceScreen, cardExcludedKeys)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        applySettingsCardListStyle(
            excludedKeys = cardExcludedKeys,
            topPaddingDp = cardTopPaddingDp,
        )
    }
}
