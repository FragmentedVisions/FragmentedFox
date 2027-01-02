/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.browser

import android.content.Context
import android.view.View
import mozilla.components.feature.contextmenu.ContextMenuCandidate
import mozilla.components.feature.contextmenu.ContextMenuUseCases
import mozilla.components.ui.widgets.DefaultSnackbarDelegate
import mozilla.components.ui.widgets.SnackbarDelegate
import org.mozilla.fenix.ext.components
import org.mozilla.fenix.settings.downloads.DownloadLocationManager
import org.mozilla.fenix.trackingprotection.adaptive.GhostUrlCleaner

object CustomTabContextMenuCandidate {
    /**
     * Returns the default list of context menu candidates for custom tabs/external apps.
     *
     */
    fun defaultCandidates(
        context: Context,
        contextMenuUseCases: ContextMenuUseCases,
        snackBarParentView: View,
        snackbarDelegate: SnackbarDelegate = DefaultSnackbarDelegate(),
    ): List<ContextMenuCandidate> {
        val urlTransformer: (mozilla.components.browser.state.state.SessionState, String) -> String = { tab, url ->
            GhostUrlCleaner.cleanIfEnabled(
                rawUrl = url,
                blocker = context.components.core.adaptiveTrackerBlocker,
                isPrivate = tab.content.private,
            ) ?: url
        }
        return listOf(
            ContextMenuCandidate.createCopyLinkCandidate(
                context = context,
                snackBarParentView = snackBarParentView,
                snackbarDelegate = snackbarDelegate,
                urlTransformer = urlTransformer,
            ),
            ContextMenuCandidate.createShareLinkCandidate(
                context = context,
                urlTransformer = urlTransformer,
            ),
        ContextMenuCandidate.createSaveImageCandidate(
            context = context,
            contextMenuUseCases = contextMenuUseCases,
            downloadsLocation = {
                DownloadLocationManager(context.components.settings, context.contentResolver).defaultLocation
            },
        ),
        ContextMenuCandidate.createSaveVideoAudioCandidate(
            context = context,
            contextMenuUseCases = contextMenuUseCases,
            downloadsLocation = {
                DownloadLocationManager(context.components.settings, context.contentResolver).defaultLocation
            },
        ),
            ContextMenuCandidate.createCopyImageLocationCandidate(
                context,
                snackBarParentView,
                snackbarDelegate,
            ),
        )
    }
}
