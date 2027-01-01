/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.addons

import android.content.Context
import androidx.appcompat.app.AlertDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import mozilla.components.concept.engine.webextension.InstallationMethod
import mozilla.components.feature.addons.AddonManager
import mozilla.components.support.base.log.logger.Logger
import org.mozilla.fenix.R
import org.mozilla.fenix.utils.Settings

/**
 * Offers once to install the recommended content blockers from the add-ons site.
 * Nothing is installed unless the user accepts the dialog.
 */
class DefaultExtensionsPrompt(
    private val context: Context,
    private val settings: Settings,
    private val addonManager: AddonManager,
) {
    private val logger = Logger("DefaultExtensionsPrompt")
    private var activeDialog: AlertDialog? = null

    fun showIfNeeded() {
        if (settings.hasSeenDefaultExtensionsPrompt || activeDialog?.isShowing == true) {
            return
        }
        activeDialog = MaterialAlertDialogBuilder(context)
            .setTitle(R.string.default_extensions_title)
            .setMessage(R.string.default_extensions_message)
            .setPositiveButton(R.string.default_extensions_install) { _, _ ->
                settings.hasSeenDefaultExtensionsPrompt = true
                install()
            }
            .setNegativeButton(R.string.default_extensions_not_now) { _, _ ->
                settings.hasSeenDefaultExtensionsPrompt = true
            }
            .setOnCancelListener {
                settings.hasSeenDefaultExtensionsPrompt = true
            }
            .setOnDismissListener {
                activeDialog = null
            }
            .show()
    }

    private fun install(index: Int = 0) {
        if (index >= EXTENSION_URLS.size) {
            return
        }
        val url = EXTENSION_URLS[index]
        addonManager.installAddon(
            url = url,
            installationMethod = InstallationMethod.MANAGER,
            onSuccess = { addon ->
                addonManager.setAddonAllowedInPrivateBrowsing(
                    addon = addon,
                    allowed = true,
                    onSuccess = { install(index + 1) },
                    onError = {
                        logger.error("Failed to allow ${addon.id} in private tabs", it)
                        install(index + 1)
                    },
                )
            },
            onError = {
                logger.error("Failed to install $url", it)
                install(index + 1)
            },
        )
    }

    private companion object {
        const val AMO_DOWNLOADS = "https://addons.mozilla.org/firefox/downloads/latest"
        val EXTENSION_URLS = listOf(
            "$AMO_DOWNLOADS/ublock-origin/latest.xpi",
            "$AMO_DOWNLOADS/privacy-badger17/latest.xpi",
        )
    }
}
