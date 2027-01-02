/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.settings.trustpanel.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import org.mozilla.fenix.R
import org.mozilla.fenix.components.menu.compose.MenuScaffold
import org.mozilla.fenix.components.menu.compose.header.SubmenuHeader
import org.mozilla.fenix.theme.FirefoxTheme
import org.mozilla.fenix.trackingprotection.TrackerBuckets
import org.mozilla.fenix.trackingprotection.TrackingProtectionCategory
import org.mozilla.fenix.trackingprotection.TrackingProtectionCategory.CROSS_SITE_TRACKING_COOKIES
import org.mozilla.fenix.trackingprotection.TrackingProtectionCategory.CRYPTOMINERS
import org.mozilla.fenix.trackingprotection.TrackingProtectionCategory.FINGERPRINTERS
import org.mozilla.fenix.trackingprotection.TrackingProtectionCategory.SOCIAL_MEDIA_TRACKERS
import org.mozilla.fenix.trackingprotection.TrackingProtectionCategory.TRACKING_CONTENT
import mozilla.components.ui.icons.R as iconsR

private val TRACKER_PANEL_CARD_SHAPE = RoundedCornerShape(16.dp)
private val TRACKER_PANEL_BADGE_SHAPE = RoundedCornerShape(10.dp)

@Composable
internal fun TrackersBlockedPanel(
    title: String,
    numberOfTrackersBlocked: Int,
    numberOfTrackersBlockedThisWeek: Int,
    bucketedTrackers: TrackerBuckets,
    onTrackerCategoryClick: (TrackingProtectionCategory) -> Unit,
    onTrackersBlockedThisWeekClicked: () -> Unit,
    onBackButtonClick: () -> Unit,
    onGhostVisionSettingsClick: () -> Unit = {},
) {
    val activeCategories = TrackingProtectionCategory.entries
        .filter { bucketedTrackers.get(it, true).isNotEmpty() }

    MenuScaffold(
        header = {
            SubmenuHeader(
                header = title,
                onClick = onBackButtonClick,
            )
        },
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = pluralStringResource(
                    R.plurals.trackers_blocked_panel_total_num_trackers_blocked_2,
                    numberOfTrackersBlocked,
                    numberOfTrackersBlocked,
                ),
                modifier = Modifier
                    .padding(horizontal = 4.dp)
                    .semantics { heading() },
                color = MaterialTheme.colorScheme.primary,
                style = FirefoxTheme.typography.subtitle2,
                fontWeight = FontWeight.SemiBold,
            )

            Spacer(modifier = Modifier.height(8.dp))

            if (activeCategories.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(TRACKER_PANEL_CARD_SHAPE)
                        .background(MaterialTheme.colorScheme.surfaceBright)
                        .border(
                            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                            shape = TRACKER_PANEL_CARD_SHAPE,
                        ),
                ) {
                    activeCategories.forEachIndexed { index, trackingProtectionCategory ->
                        TrackerPanelRow(
                            label = trackingProtectionCategory.displayLabel(
                                bucketedTrackers.get(trackingProtectionCategory, true).size,
                            ),
                            iconRes = trackingProtectionCategory.icon,
                            onClick = { onTrackerCategoryClick(trackingProtectionCategory) },
                        )
                        if (index < activeCategories.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                thickness = 0.5.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(TRACKER_PANEL_CARD_SHAPE)
                    .background(MaterialTheme.colorScheme.surfaceBright)
                    .border(
                        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                        shape = TRACKER_PANEL_CARD_SHAPE,
                    ),
            ) {
                TrackerPanelRow(
                    label = pluralStringResource(
                        R.plurals.trackers_blocked_panel_num_trackers_blocked_this_week_2,
                        numberOfTrackersBlockedThisWeek,
                        numberOfTrackersBlockedThisWeek,
                    ),
                    iconRes = iconsR.drawable.mozac_ic_shield_checkmark_24,
                    onClick = onTrackersBlockedThisWeekClicked,
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(TRACKER_PANEL_CARD_SHAPE)
                    .background(MaterialTheme.colorScheme.surfaceBright)
                    .border(
                        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                        shape = TRACKER_PANEL_CARD_SHAPE,
                    ),
            ) {
                TrackerPanelRow(
                    label = stringResource(R.string.adaptive_tracker_trust_panel_manage),
                    iconRes = iconsR.drawable.mozac_ic_shield_checkmark_24,
                    onClick = onGhostVisionSettingsClick,
                )
            }
        }
    }
}

@Composable
private fun TrackerPanelRow(
    label: String,
    iconRes: Int,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .background(
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                    shape = TRACKER_PANEL_BADGE_SHAPE,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(id = iconRes),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
        }

        Spacer(modifier = Modifier.width(14.dp))

        Text(
            text = label,
            modifier = Modifier.weight(1f),
            style = FirefoxTheme.typography.body1,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )

        Spacer(modifier = Modifier.width(8.dp))

        Icon(
            painter = painterResource(iconsR.drawable.mozac_ic_chevron_right_16),
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
@ReadOnlyComposable
private fun TrackingProtectionCategory.displayLabel(count: Int): String = LocalResources.current.getQuantityString(
    when (this) {
        SOCIAL_MEDIA_TRACKERS -> R.plurals.trackers_blocked_panel_num_social_media_trackers
        CROSS_SITE_TRACKING_COOKIES -> R.plurals.trackers_blocked_panel_num_cross_site_cookies
        CRYPTOMINERS -> R.plurals.trackers_blocked_panel_num_cryptominers
        FINGERPRINTERS -> R.plurals.trackers_blocked_panel_num_fingerprinters
        TRACKING_CONTENT -> R.plurals.trackers_blocked_panel_num_trackers_2
    },
    count,
    count,
)

@PreviewLightDark
@Composable
private fun TrackersBlockedPanelPreview() {
    FirefoxTheme {
        Column(
            modifier = Modifier
                .background(color = MaterialTheme.colorScheme.surface),
        ) {
            TrackersBlockedPanel(
                title = "Example",
                numberOfTrackersBlocked = 0,
                numberOfTrackersBlockedThisWeek = 33,
                bucketedTrackers = TrackerBuckets(),
                onTrackerCategoryClick = {},
                onTrackersBlockedThisWeekClicked = {},
                onBackButtonClick = {},
            )
        }
    }
}
