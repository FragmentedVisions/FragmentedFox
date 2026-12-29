/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.crashes

import android.view.ViewGroup.MarginLayoutParams
import androidx.annotation.VisibleForTesting
import androidx.navigation.NavController
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch
import mozilla.components.browser.state.selector.findTabOrCustomTabOrSelectedTab
import mozilla.components.browser.state.selector.normalTabs
import mozilla.components.browser.state.selector.privateTabs
import mozilla.components.browser.state.state.EngineState
import mozilla.components.browser.state.store.BrowserStore
import mozilla.components.concept.toolbar.ScrollableToolbar
import mozilla.components.lib.state.ext.flow
import mozilla.components.support.base.feature.LifecycleAwareFeature
import org.mozilla.fenix.components.AppStore
import org.mozilla.fenix.components.Components

/**
 * Helper for observing [BrowserStore] and show an in-app crash recovery view for tabs with content crashes.
 *
 * @param browserStore [BrowserStore] observed for any changes related to [EngineState.crashed].
 * @param appStore [AppStore] used to observe orientation changes for toolbar margins.
 * @param toolbar [ScrollableToolbar] that will be expanded when showing the in-app crash recovery view.
 * @param components [Components] allowing interactions with other app features.
 * @param navController [NavController] used to navigate to other parts of the app.
 * @param customTabSessionId [String] Id of the tab or custom tab which should be observed for [EngineState.crashed]
 * depending on which the [CrashContentView] provided by [viewProvider] will be shown or hidden.
 * @param dispatcher The [CoroutineDispatcher] to use for launching coroutines. Defaults to [Dispatchers.Main].
 * @param getTopToolbarHeightValue Function to provide the top toolbar height.
 * @param getBottomToolbarHeightValue Function to provide the bottom toolbar height.
 */
@Suppress("LongParameterList")
class CrashContentIntegration(
    private val browserStore: BrowserStore,
    private val appStore: AppStore,
    private val toolbar: ScrollableToolbar,
    private val components: Components,
    private val navController: NavController,
    private val customTabSessionId: String?,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Main,
    private val getTopToolbarHeightValue: (includeTabStripIfAvailable: Boolean) -> Int,
    private val getBottomToolbarHeightValue: (includeNavBarIfEnabled: Boolean) -> Int,
) : LifecycleAwareFeature {

    /**
     * Nullable provider to provide the [CrashContentView]
     * which will be shown if the current tab is marked as crashed.
     */
    internal var viewProvider: (() -> CrashContentView)? = null
    internal var existingViewProvider: (() -> CrashContentView?)? = null

    private var scope: CoroutineScope? = null
    private val crashReporterView: CrashContentView?
        get() = viewProvider?.invoke()
    private val existingCrashReporterView: CrashContentView?
        get() = existingViewProvider?.let { it.invoke() }
            .takeIf { existingViewProvider != null }
            ?: if (existingViewProvider == null) viewProvider?.invoke() else null

    override fun start() {
        val activeScope = CoroutineScope(dispatcher + SupervisorJob())
        scope = activeScope
        activeScope.launch {
            browserStore.flow()
                .mapNotNull { state -> state.findTabOrCustomTabOrSelectedTab(customTabSessionId) }
                .distinctUntilChangedBy { tab -> tab.id to tab.engineState.crashed }
                .collect { tab ->
                    if (tab.engineState.crashed) {
                        toolbar.expand()

                        crashReporterView?.apply {
                            val tabCountProvider = {
                                if (tab.content.private) {
                                    browserStore.state.privateTabs.size
                                } else {
                                    browserStore.state.normalTabs.size
                                }
                            }
                            val controller = CrashReporterController(
                                sessionId = tab.id,
                                currentNumberOfTabs = tabCountProvider(),
                                components = components,
                                navController = navController,
                                getCurrentNumberOfTabs = tabCountProvider,
                            )

                            show(controller)

                            updateVerticalMargins()
                        }
                    } else {
                        existingCrashReporterView?.hide()
                    }
                }
        }

        activeScope.launch {
            appStore.flow()
                .distinctUntilChangedBy { it.orientation }
                .map { it.orientation }
                .collect {
                    updateVerticalMargins()
                }
        }
    }

    override fun stop() {
        scope?.cancel()
        scope = null
    }

    @VisibleForTesting
    internal fun updateVerticalMargins() = existingCrashReporterView?.apply {
        with(layoutParams as MarginLayoutParams) {
            // TabStrip and navBar are not used in custom tabs
            topMargin = getTopToolbarHeightValue(customTabSessionId == null)
            bottomMargin = getBottomToolbarHeightValue(customTabSessionId == null)
        }
        requestLayout()
    }
}
