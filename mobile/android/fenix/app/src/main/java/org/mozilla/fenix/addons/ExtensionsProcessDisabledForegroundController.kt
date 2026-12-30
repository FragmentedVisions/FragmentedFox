/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.addons

import android.annotation.SuppressLint
import android.content.Context
import android.view.LayoutInflater
import android.widget.Button
import android.widget.TextView
import androidx.annotation.UiContext
import androidx.lifecycle.LifecycleOwner
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChangedBy
import mozilla.components.browser.state.action.ExtensionsProcessAction
import mozilla.components.browser.state.store.BrowserStore
import mozilla.components.lib.state.ext.flowScoped
import mozilla.components.support.ktx.android.content.appName
import mozilla.components.support.webextensions.ExtensionsProcessDisabledPromptObserver
import org.mozilla.fenix.R
import org.mozilla.fenix.components.AppStore
import org.mozilla.fenix.ext.components

/**
 * Controller for handling extensions process spawning disabled events. When the app is in
 * foreground this will call for a dialog to decide on correct action to take (retry enabling
 * process spawning or disable extensions).
 *
 * @param context to show the AlertDialog
 * @param browserStore The [BrowserStore] which holds the state for showing the dialog
 * @param appStore The [AppStore] containing the application state
 * @param builder to use for creating the dialog which can be styled as needed
 * @param appName to be added to the message. Optional and mainly relevant for testing
 * @param dispatcher The [CoroutineDispatcher] to use for the observer logic.
 */
class ExtensionsProcessDisabledForegroundController(
    @UiContext private val context: Context,
    private val browserStore: BrowserStore = context.components.core.store,
    appStore: AppStore = context.components.appStore,
    private val builderProvider: () -> MaterialAlertDialogBuilder = { MaterialAlertDialogBuilder(context) },
    private val appName: String = context.appName,
    dispatcher: CoroutineDispatcher = Dispatchers.Main,
) : ExtensionsProcessDisabledPromptObserver(
    store = browserStore,
    shouldCancelOnStop = true,
    dispatcher = dispatcher,
    onShowExtensionsProcessDisabledPrompt = {},
) {
    private var activeDialog: androidx.appcompat.app.AlertDialog? = null

    constructor(
        @UiContext context: Context,
        browserStore: BrowserStore,
        appStore: AppStore,
        builder: MaterialAlertDialogBuilder,
        appName: String,
        dispatcher: CoroutineDispatcher,
    ) : this(
        context = context,
        browserStore = browserStore,
        appStore = appStore,
        builderProvider = { builder },
        appName = appName,
        dispatcher = dispatcher,
    )

    private var promptScope: kotlinx.coroutines.CoroutineScope? = null

    init {
        // Use super's observer only for store tracking via overridden start/stop below.
        this.appStoreRef = appStore
    }

    private var appStoreRef: AppStore = appStore

    override fun start() {
        if (promptScope == null) {
            promptScope = browserStore.flowScoped(dispatcher = Dispatchers.Main) { flow ->
                flow.distinctUntilChangedBy { it.showExtensionsProcessDisabledPrompt }
                    .collect { state ->
                        if (state.showExtensionsProcessDisabledPrompt && appStoreRef.state.isForeground) {
                            presentDialog()
                        }
                    }
            }
        }
    }

    override fun stop() {
        promptScope?.cancel()
        promptScope = null
        dismissActiveDialog()
    }

    override fun onDestroy(owner: LifecycleOwner) {
        stop()
        super.onDestroy(owner)
    }

    private fun dismissActiveDialog() {
        activeDialog?.dismiss()
        activeDialog = null
    }

    @SuppressLint("InflateParams")
    private fun presentDialog() {
        if (activeDialog?.isShowing == true) {
            return
        }

        val message = context.getString(R.string.extension_process_crash_dialog_message, appName)
        val layout = LayoutInflater.from(context)
            .inflate(R.layout.crash_extension_dialog, null, false)
        layout?.apply {
            findViewById<TextView>(R.id.message)?.text = message
            findViewById<Button>(R.id.positive)?.setOnClickListener {
                browserStore.dispatch(ExtensionsProcessAction.ShowPromptAction(false))
                browserStore.dispatch(ExtensionsProcessAction.EnabledAction)
                dismissActiveDialog()
            }
            findViewById<Button>(R.id.negative)?.setOnClickListener {
                browserStore.dispatch(ExtensionsProcessAction.ShowPromptAction(false))
                browserStore.dispatch(ExtensionsProcessAction.DisabledAction)
                dismissActiveDialog()
            }
        }
        val builder = builderProvider().apply {
            setCancelable(false)
            setView(layout)
            setTitle(R.string.extension_process_crash_dialog_title)
        }

        activeDialog = builder.show()?.also { dialog ->
            dialog.setOnDismissListener {
                if (activeDialog === dialog) {
                    activeDialog = null
                }
            }
        }
    }
}
