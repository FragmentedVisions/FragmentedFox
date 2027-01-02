/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.settings.trustpanel.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import org.mozilla.fenix.trackingprotection.adaptive.GhostVisionPageDomain
import org.mozilla.fenix.trackingprotection.adaptive.TrackerAction
import mozilla.components.ui.icons.R as iconsR

private val TRACKER_PANEL_CARD_SHAPE = RoundedCornerShape(16.dp)
private val TRACKER_PANEL_BADGE_SHAPE = RoundedCornerShape(10.dp)
private const val MAX_INLINE_GHOSTVISION_DOMAINS = 25

@Composable
internal fun TrackersBlockedPanel(
    title: String,
    numberOfTrackersBlocked: Int,
    numberOfTrackersBlockedThisWeek: Int,
    bucketedTrackers: TrackerBuckets,
    onTrackerCategoryClick: (TrackingProtectionCategory) -> Unit,
    onTrackersBlockedThisWeekClicked: () -> Unit,
    onBackButtonClick: () -> Unit,
    ghostVisionDomains: List<GhostVisionPageDomain> = emptyList(),
    onGhostVisionDomainActionChange: (String, TrackerAction) -> Unit = { _, _ -> },
    onGhostVisionSettingsClick: () -> Unit = {},
) {
    val activeCategories = TrackingProtectionCategory.entries
        .filter { bucketedTrackers.get(it, true).isNotEmpty() }
    var hasChangedOverride by remember(title) { mutableStateOf(false) }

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

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.adaptive_tracker_title),
                    modifier = Modifier.semantics { heading() },
                    color = MaterialTheme.colorScheme.primary,
                    style = FirefoxTheme.typography.subtitle2,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = stringResource(R.string.adaptive_tracker_trust_panel_settings),
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onGhostVisionSettingsClick)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = FirefoxTheme.typography.caption,
                    fontWeight = FontWeight.Medium,
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (ghostVisionDomains.isEmpty()) {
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
            } else {
                val visibleDomains = ghostVisionDomains.take(MAX_INLINE_GHOSTVISION_DOMAINS)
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
                    visibleDomains.forEachIndexed { index, entry ->
                        GhostVisionDomainRow(
                            entry = entry,
                            onActionSelected = { action ->
                                hasChangedOverride = true
                                onGhostVisionDomainActionChange(entry.domain, action)
                            },
                        )
                        if (index < visibleDomains.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                thickness = 0.5.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f),
                            )
                        }
                    }
                }
                if (hasChangedOverride) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.adaptive_tracker_trust_panel_reload_hint),
                        modifier = Modifier.padding(horizontal = 4.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = FirefoxTheme.typography.caption,
                    )
                }
            }
        }
    }
}

@Composable
private fun GhostVisionDomainRow(
    entry: GhostVisionPageDomain,
    onActionSelected: (TrackerAction) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = entry.domain,
                modifier = Modifier.weight(1f),
                style = FirefoxTheme.typography.body2,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = when {
                    entry.isUserOverride -> stringResource(R.string.adaptive_tracker_source_custom)
                    entry.source.equals("QUARANTINE", ignoreCase = true) ->
                        stringResource(R.string.adaptive_tracker_source_quarantine)
                    entry.source.equals("LOCKDOWN", ignoreCase = true) ->
                        stringResource(R.string.adaptive_tracker_source_lockdown)
                    entry.source.equals("LEARNED", ignoreCase = true) ->
                        stringResource(R.string.adaptive_tracker_source_learned)
                    else -> stringResource(R.string.adaptive_tracker_source_seed)
                },
                style = FirefoxTheme.typography.caption,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ActionChoiceChip(
                label = stringResource(R.string.adaptive_tracker_action_allow),
                selected = entry.action == TrackerAction.ALLOW,
                action = TrackerAction.ALLOW,
                modifier = Modifier.weight(1f),
                onClick = { onActionSelected(TrackerAction.ALLOW) },
            )
            ActionChoiceChip(
                label = stringResource(R.string.adaptive_tracker_action_cookies_short),
                selected = entry.action == TrackerAction.COOKIE_BLOCK,
                action = TrackerAction.COOKIE_BLOCK,
                modifier = Modifier.weight(1f),
                onClick = { onActionSelected(TrackerAction.COOKIE_BLOCK) },
            )
            ActionChoiceChip(
                label = stringResource(R.string.adaptive_tracker_action_block),
                selected = entry.action == TrackerAction.BLOCK,
                action = TrackerAction.BLOCK,
                modifier = Modifier.weight(1f),
                onClick = { onActionSelected(TrackerAction.BLOCK) },
            )
        }
    }
}

@Composable
private fun ActionChoiceChip(
    label: String,
    selected: Boolean,
    action: TrackerAction,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val borderColor = when {
        selected && action == TrackerAction.BLOCK -> MaterialTheme.colorScheme.error
        selected && action == TrackerAction.COOKIE_BLOCK -> MaterialTheme.colorScheme.primary
        selected && action == TrackerAction.ALLOW -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
    }
    val textColor = when {
        selected && action == TrackerAction.BLOCK -> MaterialTheme.colorScheme.error
        selected -> MaterialTheme.colorScheme.onSurface
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val bgColor = if (selected) {
        MaterialTheme.colorScheme.surfaceVariant
    } else {
        MaterialTheme.colorScheme.surfaceBright
    }

    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(999.dp),
        color = bgColor,
        border = BorderStroke(if (selected) 1.5.dp else 0.75.dp, borderColor),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = FirefoxTheme.typography.caption,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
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
