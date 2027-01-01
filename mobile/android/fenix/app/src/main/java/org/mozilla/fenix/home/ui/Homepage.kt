/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.home.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.mozilla.fenix.R
import org.mozilla.fenix.home.collections.CollectionsState
import org.mozilla.fenix.home.fake.FakeHomepagePreview
import org.mozilla.fenix.home.interactor.HomepageInteractor
import org.mozilla.fenix.home.store.HeaderState
import org.mozilla.fenix.home.store.HomepageState
import org.mozilla.fenix.home.topsites.TopSiteColors
import org.mozilla.fenix.home.ui.HomepageTestTag.HOMEPAGE
import org.mozilla.fenix.theme.FirefoxTheme
import org.mozilla.fenix.theme.Theme
import org.mozilla.fenix.trackingprotection.TrackersBlockedCard
import mozilla.components.ui.icons.R as iconsR

/**
 * Top level composable for the homepage.
 *
 * @param state State representing the homepage.
 * @param interactor [HomepageInteractor] for interactions with the homepage UI.
 * @param onTopSitesItemBound Invoked during the composition of a top site item.
 * @param modifier [Modifier] to be applied to the layout.
 * @param dashboardContent Optional personal dashboard content rendered in normal browsing mode.
 */
@Suppress("LongMethod", "CyclomaticComplexMethod", "CognitiveComplexMethod")
@Composable
internal fun Homepage(
    state: HomepageState,
    interactor: HomepageInteractor,
    onTopSitesItemBound: () -> Unit,
    modifier: Modifier = Modifier,
    dashboardContent: (@Composable () -> Unit)? = null,
) {
    val scrollState = rememberScrollState()
    val browsingModeChanged = interactor::onPrivateModeButtonClicked

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .semantics {
                    testTagsAsResourceId = true
                    testTag = HOMEPAGE
                }
                .pointerInput(state.isSearchInProgress) {
                    if (state.isSearchInProgress) {
                        awaitEachGesture {
                            awaitFirstDown(false, PointerEventPass.Initial)
                            interactor.onHomeContentFocusedWhileSearchIsActive()
                        }
                    }
                }
                .verticalScroll(scrollState),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            when (val headerState = state.headerState) {
                is HeaderState.Normal -> {
                    HomepageHeader(
                        wordmarkTextColor = headerState.wordmarkTextColor,
                        privateBrowsingButtonColor = headerState.privateBrowsingButtonColor,
                        browsingMode = state.browsingMode,
                        browsingModeChanged = browsingModeChanged,
                    )
                }
            }

            if (state.firstFrameDrawn) {
                with(state) {
                    when (this) {
                        is HomepageState.Private -> {
                            PrivateBrowsingDescription(
                                onLearnMoreClick = interactor::onLearnMoreClicked,
                            )
                        }

                        is HomepageState.Normal -> {
                            if (showPrivacyReport) {
                                TrackersBlockedCard(
                                    trackersBlockedCount = trackersBlockedCount,
                                    onPrivacyReportTapped = interactor::onPrivacyReportTapped,
                                    modifier = Modifier.padding(top = 4.dp),
                                )
                            }

                            dashboardContent?.invoke()

                            Spacer(Modifier.height(bottomPadding.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
@PreviewLightDark
private fun HomepagePreview() {
    FirefoxTheme {
        Surface {
            Homepage(
                state = HomepageState.Normal(
                    topSites = FakeHomepagePreview.topSites(),
                    recentTabs = FakeHomepagePreview.recentTabs(),
                    syncedTab = FakeHomepagePreview.recentSyncedTab(),
                    bookmarks = FakeHomepagePreview.bookmarks(),
                    recentlyVisited = FakeHomepagePreview.recentHistory(),
                    collectionsState = CollectionsState.Gone,
                    showTopSites = true,
                    showRecentTabs = true,
                    showRecentSyncedTab = true,
                    showBookmarks = true,
                    showRecentlyVisited = true,
                    showCollections = true,
                    showPrivacyReport = true,
                    trackersBlockedCount = 754,
                    headerState = HeaderState.Normal(
                        wordmarkTextColor = null,
                        privateBrowsingButtonColor = colorResource(
                            getAttr(
                                iconsR.attr.mozac_ic_private_mode_circle_fill_icon_color,
                            ),
                        ),
                    ),
                    firstFrameDrawn = true,
                    topSiteColors = TopSiteColors.colors(),
                    cardBackgroundColor = MaterialTheme.colorScheme.surfaceBright,
                    buttonTextColor = ButtonDefaults.buttonColors().contentColor,
                    buttonBackgroundColor = ButtonDefaults.buttonColors().containerColor,
                    isSearchInProgress = false,
                    bottomPadding = 68,
                    showTopSitesHeader = true,
                ),
                interactor = FakeHomepagePreview.homepageInteractor,
                onTopSitesItemBound = {},
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
@PreviewLightDark
private fun HomepagePreviewCollections() {
    FirefoxTheme {
        Surface {
            Homepage(
                state = HomepageState.Normal(
                    topSites = FakeHomepagePreview.topSites(),
                    recentTabs = FakeHomepagePreview.recentTabs(),
                    syncedTab = FakeHomepagePreview.recentSyncedTab(),
                    bookmarks = FakeHomepagePreview.bookmarks(),
                    recentlyVisited = FakeHomepagePreview.recentHistory(),
                    collectionsState = FakeHomepagePreview.collectionState(),
                    showTopSites = false,
                    showRecentTabs = false,
                    showRecentSyncedTab = false,
                    showBookmarks = false,
                    showRecentlyVisited = true,
                    showCollections = true,
                    showPrivacyReport = true,
                    trackersBlockedCount = 754,
                    headerState = HeaderState.Normal(
                        wordmarkTextColor = null,
                        privateBrowsingButtonColor = colorResource(
                            getAttr(
                                iconsR.attr.mozac_ic_private_mode_circle_fill_icon_color,
                            ),
                        ),
                    ),
                    firstFrameDrawn = true,
                    topSiteColors = TopSiteColors.colors(),
                    cardBackgroundColor = MaterialTheme.colorScheme.surfaceBright,
                    buttonTextColor = ButtonDefaults.buttonColors().contentColor,
                    buttonBackgroundColor = ButtonDefaults.buttonColors().containerColor,
                    isSearchInProgress = false,
                    bottomPadding = 68,
                    showTopSitesHeader = true,
                ),
                interactor = FakeHomepagePreview.homepageInteractor,
                onTopSitesItemBound = {},
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
@PreviewLightDark
private fun MinimalHomepagePreview() {
    FirefoxTheme {
        Surface {
            Homepage(
                state = HomepageState.Normal(
                    topSites = FakeHomepagePreview.topSites(),
                    recentTabs = FakeHomepagePreview.recentTabs(),
                    syncedTab = FakeHomepagePreview.recentSyncedTab(),
                    bookmarks = FakeHomepagePreview.bookmarks(),
                    recentlyVisited = FakeHomepagePreview.recentHistory(),
                    collectionsState = FakeHomepagePreview.collectionState(),
                    showTopSites = true,
                    showRecentTabs = false,
                    showRecentSyncedTab = false,
                    showBookmarks = false,
                    showRecentlyVisited = false,
                    showCollections = false,
                    showPrivacyReport = true,
                    trackersBlockedCount = 754,
                    headerState = HeaderState.Normal(
                        wordmarkTextColor = null,
                        privateBrowsingButtonColor = colorResource(
                            getAttr(
                                iconsR.attr.mozac_ic_private_mode_circle_fill_icon_color,
                            ),
                        ),
                    ),
                    firstFrameDrawn = true,
                    topSiteColors = TopSiteColors.colors(),
                    cardBackgroundColor = MaterialTheme.colorScheme.surfaceBright,
                    buttonTextColor = ButtonDefaults.buttonColors().contentColor,
                    buttonBackgroundColor = ButtonDefaults.buttonColors().containerColor,
                    isSearchInProgress = false,
                    bottomPadding = 68,
                    showTopSitesHeader = true,
                ),
                interactor = FakeHomepagePreview.homepageInteractor,
                onTopSitesItemBound = {},
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
@Preview
private fun PrivateHomepagePreview() {
    FirefoxTheme(theme = Theme.Private) {
        Homepage(
            state = HomepageState.Private(
                headerState = HeaderState.Normal(
                    wordmarkTextColor = null,
                    privateBrowsingButtonColor = colorResource(
                        getAttr(
                            iconsR.attr.mozac_ic_private_mode_circle_fill_icon_color,
                        ),
                    ),
                ),
                firstFrameDrawn = true,
                isSearchInProgress = false,
            ),
            interactor = FakeHomepagePreview.homepageInteractor,
            onTopSitesItemBound = {},
            modifier = Modifier.fillMaxSize(),
        )
    }
}

internal val horizontalMargin: Dp
    @Composable
    @ReadOnlyComposable
    get() = dimensionResource(R.dimen.home_item_horizontal_margin)

private val verticalMargin: Dp
    @Composable
    @ReadOnlyComposable
    get() = dimensionResource(R.dimen.home_item_vertical_margin)
