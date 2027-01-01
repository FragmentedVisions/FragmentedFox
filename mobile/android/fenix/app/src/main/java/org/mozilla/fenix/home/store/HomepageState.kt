/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.home.store

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import mozilla.components.ui.icons.R
import org.mozilla.fenix.browser.browsingmode.BrowsingMode
import org.mozilla.fenix.browser.browsingmode.BrowsingModeManager
import org.mozilla.fenix.components.appstate.AppState
import org.mozilla.fenix.components.toolbar.ToolbarPosition
import org.mozilla.fenix.home.ui.getAttr
import org.mozilla.fenix.utils.Settings

/**
 * State object that describes the homepage.
 */
internal sealed class HomepageState {

    /**
     * Data related to the header of the homepage.
     */
    abstract val headerState: HeaderState

    /**
     * Flag indicating whether the first frame of the homescreen has been drawn.
     */
    abstract val firstFrameDrawn: Boolean

    /**
     * Whether search is currently active on the homepage.
     */
    abstract val isSearchInProgress: Boolean

    /**
     * State type corresponding with private browsing mode.
     *
     * @property headerState State related to the header of the homepage.
     * @property firstFrameDrawn Flag indicating whether the first frame of the homescreen has been drawn.
     * @property isSearchInProgress Whether search is currently active on the homepage.
     */
    internal data class Private(
        override val headerState: HeaderState,
        override val firstFrameDrawn: Boolean = false,
        override val isSearchInProgress: Boolean,
    ) : HomepageState()

    /**
     * State corresponding with the homepage in normal browsing mode.
     *
     * @property showPrivacyReport Whether to show the privacy report section.
     * @property trackersBlockedCount The number of trackers blocked for the privacy report.
     * @property headerState State related to the header of the homepage.
     * @property firstFrameDrawn Flag indicating whether the first frame of the homescreen has been drawn.
     * @property isSearchInProgress Whether search is currently active on the homepage.
     * @property bottomPadding Amount of padding to display at the bottom of the homepage.
     */
    internal data class Normal(
        val showPrivacyReport: Boolean,
        val trackersBlockedCount: Int,
        override val headerState: HeaderState,
        override val firstFrameDrawn: Boolean = false,
        override val isSearchInProgress: Boolean,
        val bottomPadding: Int,
    ) : HomepageState()

    val browsingMode: BrowsingMode
        get() = when (this) {
            is Normal -> BrowsingMode.Normal
            is Private -> BrowsingMode.Private
        }

    companion object {
        private const val BOTTOM_PADDING_TOP_TOOLBAR = 68
        private const val BOTTOM_PADDING_BOTTOM_TOOLBAR = 32

        /**
         * Builds a new [HomepageState] from the current [AppState] and [Settings].
         *
         * @param appState State to build the [HomepageState] from.
         * @param browsingModeManager Manager holding current state of whether the browser is in private mode or not.
         * @param settings [Settings] corresponding to how the homepage should be displayed.
         */
        @Composable
        internal fun build(
            appState: AppState,
            browsingModeManager: BrowsingModeManager,
            settings: Settings,
        ): HomepageState {
            return if (browsingModeManager.mode.isPrivate) {
                buildPrivateState(appState = appState)
            } else {
                buildNormalState(
                    appState = appState,
                    settings = settings,
                )
            }
        }

        @Composable
        private fun buildPrivateState(appState: AppState) = with(appState) {
            Private(
                headerState = buildPrivateHeaderState(),
                firstFrameDrawn = firstFrameDrawn,
                isSearchInProgress = searchState.isSearchActive,
            )
        }

        @Composable
        private fun buildNormalState(
            appState: AppState,
            settings: Settings,
        ) = with(appState) {
            Normal(
                showPrivacyReport = settings.showPrivacyReportFeature,
                trackersBlockedCount = blockedTrackersState.trackersBlockedCount,
                headerState = buildHeaderState(
                    textColor = MaterialTheme.colorScheme.onSurface,
                    privateBrowsingButtonColor = colorResource(
                        getAttr(R.attr.mozac_ic_private_mode_circle_fill_icon_color),
                    ),
                ),
                firstFrameDrawn = firstFrameDrawn,
                isSearchInProgress = searchState.isSearchActive,
                bottomPadding = if (settings.toolbarPosition == ToolbarPosition.TOP) {
                    BOTTOM_PADDING_TOP_TOOLBAR
                } else {
                    BOTTOM_PADDING_BOTTOM_TOOLBAR
                },
            )
        }
    }
}

@Composable
private fun buildHeaderState(
    textColor: Color,
    privateBrowsingButtonColor: Color,
): HeaderState {
    return HeaderState.Normal(
        wordmarkTextColor = textColor,
        privateBrowsingButtonColor = privateBrowsingButtonColor,
    )
}

@Composable
private fun buildPrivateHeaderState(): HeaderState {
    return HeaderState.Normal(
        wordmarkTextColor = null,
        privateBrowsingButtonColor = colorResource(
            getAttr(
                R.attr.mozac_ic_private_mode_circle_fill_icon_color,
            ),
        ),
    )
}

/**
 * A simple wrapper around state required for the homepage header.
 */
internal sealed class HeaderState {

    /**
     * Represents the header state for both normal and private mode.
     *
     * @property wordmarkTextColor an optional color for the wordmark text.
     * @property privateBrowsingButtonColor the color to use for the private browsing button.
     */
    data class Normal(
        val wordmarkTextColor: Color?,
        val privateBrowsingButtonColor: Color,
    ) : HeaderState()
}
