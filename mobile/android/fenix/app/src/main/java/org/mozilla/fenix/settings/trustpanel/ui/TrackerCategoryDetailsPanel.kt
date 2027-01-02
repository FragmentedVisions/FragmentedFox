/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.settings.trustpanel.ui

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import mozilla.components.support.ktx.kotlin.tryGetHostFromUrl
import org.mozilla.fenix.R
import org.mozilla.fenix.components.menu.compose.MenuScaffold
import org.mozilla.fenix.components.menu.compose.header.SubmenuHeader
import org.mozilla.fenix.theme.FirefoxTheme
import org.mozilla.fenix.trackingprotection.TrackerBuckets
import org.mozilla.fenix.trackingprotection.TrackingProtectionCategory
import org.mozilla.fenix.trackingprotection.adaptive.GhostVisionPageDomain
import org.mozilla.fenix.trackingprotection.adaptive.TrackerAction
import mozilla.components.ui.icons.R as iconsR

private val DETAILS_CARD_SHAPE = RoundedCornerShape(16.dp)
private val DETAILS_BADGE_SHAPE = RoundedCornerShape(10.dp)

@Composable
internal fun TrackerCategoryDetailsPanel(
    title: String,
    detailedTrackerCategory: TrackingProtectionCategory?,
    bucketedTrackers: TrackerBuckets,
    onBackButtonClick: () -> Unit,
    ghostVisionDomains: Map<String, GhostVisionPageDomain> = emptyMap(),
    canScopeToSite: Boolean = true,
    onGhostVisionDomainActionChange: (String, TrackerAction, Boolean) -> Unit = { _, _, _ -> },
) {
    var expandedDomain by remember(detailedTrackerCategory) { mutableStateOf<String?>(null) }
    var hasChangedOverride by remember(detailedTrackerCategory) { mutableStateOf(false) }

    MenuScaffold(
        header = {
            SubmenuHeader(
                header = title,
                onClick = onBackButtonClick,
            )
        },
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            val trackerCategoryTitle: String
            val trackerCategoryDescription: String

            if (detailedTrackerCategory == TrackingProtectionCategory.CROSS_SITE_TRACKING_COOKIES) {
                trackerCategoryTitle = stringResource(id = R.string.etp_cookies_title_2)
                trackerCategoryDescription = stringResource(id = R.string.etp_cookies_description_2)
            } else if (detailedTrackerCategory != null) {
                trackerCategoryTitle = stringResource(id = detailedTrackerCategory.title)
                trackerCategoryDescription = stringResource(id = detailedTrackerCategory.description)
            } else {
                trackerCategoryTitle = ""
                trackerCategoryDescription = ""
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(DETAILS_CARD_SHAPE)
                    .background(MaterialTheme.colorScheme.surfaceBright)
                    .border(
                        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                        shape = DETAILS_CARD_SHAPE,
                    )
                    .padding(16.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (detailedTrackerCategory != null) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .background(
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                    shape = DETAILS_BADGE_SHAPE,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = painterResource(id = detailedTrackerCategory.icon),
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }

                        Spacer(modifier = Modifier.width(12.dp))
                    }

                    Text(
                        text = trackerCategoryTitle,
                        color = MaterialTheme.colorScheme.onSurface,
                        style = FirefoxTheme.typography.headline8,
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = trackerCategoryDescription,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = FirefoxTheme.typography.body2,
                )
            }

            val blockedTrackers = detailedTrackerCategory?.let {
                bucketedTrackers.get(it, true)
            }.orEmpty().distinctBy { it.url.tryGetHostFromUrl().lowercase() }

            if (blockedTrackers.isNotEmpty()) {
                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = stringResource(id = R.string.enhanced_tracking_protection_blocked),
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .semantics { heading() },
                    color = MaterialTheme.colorScheme.primary,
                    style = FirefoxTheme.typography.subtitle2,
                    fontWeight = FontWeight.SemiBold,
                )

                if (ghostVisionDomains.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.adaptive_tracker_trust_panel_tap_hint),
                        modifier = Modifier.padding(horizontal = 4.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = FirefoxTheme.typography.caption,
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(DETAILS_CARD_SHAPE)
                        .background(MaterialTheme.colorScheme.surfaceBright)
                        .border(
                            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                            shape = DETAILS_CARD_SHAPE,
                        ),
                ) {
                    blockedTrackers.forEachIndexed { index, tracker ->
                        val host = tracker.url.tryGetHostFromUrl()
                        val hostKey = host.lowercase()
                        val gvDomain = ghostVisionDomains[hostKey]
                        val currentAction = gvDomain?.action
                            ?: if (detailedTrackerCategory == TrackingProtectionCategory.CROSS_SITE_TRACKING_COOKIES) {
                                TrackerAction.COOKIE_BLOCK
                            } else {
                                TrackerAction.BLOCK
                            }
                        val isExpanded = expandedDomain == hostKey
                        val defaultSiteScoped = canScopeToSite &&
                            !(gvDomain?.isUserOverride == true && !gvDomain.isSiteScopedOverride)
                        var siteScoped by remember(hostKey, gvDomain?.isSiteScopedOverride, gvDomain?.isUserOverride, canScopeToSite) {
                            mutableStateOf(defaultSiteScoped)
                        }

                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        expandedDomain = if (isExpanded) null else hostKey
                                    }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    painter = painterResource(id = iconsR.drawable.mozac_ic_shield_cross_24),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                                )

                                Spacer(modifier = Modifier.width(12.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = host,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        style = FirefoxTheme.typography.body2,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (gvDomain != null) {
                                        Text(
                                            text = sourceLabel(gvDomain),
                                            style = FirefoxTheme.typography.caption,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(8.dp))

                                TrackerStatusPill(action = currentAction)
                            }

                            AnimatedVisibility(visible = isExpanded) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    if (canScopeToSite) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            ScopeChoiceChip(
                                                label = stringResource(R.string.adaptive_tracker_scope_this_site),
                                                selected = siteScoped,
                                                modifier = Modifier.weight(1f),
                                                onClick = { siteScoped = true },
                                            )
                                            ScopeChoiceChip(
                                                label = stringResource(R.string.adaptive_tracker_scope_all_sites),
                                                selected = !siteScoped,
                                                modifier = Modifier.weight(1f),
                                                onClick = { siteScoped = false },
                                            )
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        val targetDomain = gvDomain?.domain ?: host
                                        ActionChoiceChip(
                                            label = stringResource(R.string.adaptive_tracker_action_allow),
                                            selected = currentAction == TrackerAction.ALLOW,
                                            action = TrackerAction.ALLOW,
                                            modifier = Modifier.weight(1f),
                                            onClick = {
                                                hasChangedOverride = true
                                                onGhostVisionDomainActionChange(
                                                    targetDomain,
                                                    TrackerAction.ALLOW,
                                                    siteScoped,
                                                )
                                            },
                                        )
                                        ActionChoiceChip(
                                            label = stringResource(R.string.adaptive_tracker_action_cookies_short),
                                            selected = currentAction == TrackerAction.COOKIE_BLOCK,
                                            action = TrackerAction.COOKIE_BLOCK,
                                            modifier = Modifier.weight(1f),
                                            onClick = {
                                                hasChangedOverride = true
                                                onGhostVisionDomainActionChange(
                                                    targetDomain,
                                                    TrackerAction.COOKIE_BLOCK,
                                                    siteScoped,
                                                )
                                            },
                                        )
                                        ActionChoiceChip(
                                            label = stringResource(R.string.adaptive_tracker_action_block),
                                            selected = currentAction == TrackerAction.BLOCK,
                                            action = TrackerAction.BLOCK,
                                            modifier = Modifier.weight(1f),
                                            onClick = {
                                                hasChangedOverride = true
                                                onGhostVisionDomainActionChange(
                                                    targetDomain,
                                                    TrackerAction.BLOCK,
                                                    siteScoped,
                                                )
                                            },
                                        )
                                    }
                                }
                            }
                        }

                        if (index < blockedTrackers.lastIndex) {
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
private fun sourceLabel(entry: GhostVisionPageDomain): String = when {
    entry.isSiteScopedOverride || entry.source.equals("SITE_USER", ignoreCase = true) ->
        stringResource(R.string.adaptive_tracker_source_site_custom)
    entry.isUserOverride -> stringResource(R.string.adaptive_tracker_source_custom)
    entry.source.equals("CNAME", ignoreCase = true) ->
        stringResource(R.string.adaptive_tracker_source_cname)
    entry.source.equals("QUARANTINE", ignoreCase = true) ->
        stringResource(R.string.adaptive_tracker_source_quarantine)
    entry.source.equals("LOCKDOWN", ignoreCase = true) ->
        stringResource(R.string.adaptive_tracker_source_lockdown)
    entry.source.equals("LEARNED", ignoreCase = true) ->
        stringResource(R.string.adaptive_tracker_source_learned)
    else -> stringResource(R.string.adaptive_tracker_source_seed)
}

@Composable
private fun ScopeChoiceChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val borderColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
    }
    val textColor = if (selected) {
        MaterialTheme.colorScheme.onSurface
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val bgColor = if (selected) {
        MaterialTheme.colorScheme.surfaceVariant
    } else {
        MaterialTheme.colorScheme.surfaceBright
    }

    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color = bgColor,
        border = BorderStroke(if (selected) 1.dp else 0.75.dp, borderColor),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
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
private fun TrackerStatusPill(action: TrackerAction) {
    val label = when (action) {
        TrackerAction.BLOCK -> stringResource(R.string.adaptive_tracker_action_blocked_short)
        TrackerAction.COOKIE_BLOCK -> stringResource(R.string.adaptive_tracker_action_cookies_short)
        TrackerAction.ALLOW -> stringResource(R.string.adaptive_tracker_action_allowed_short)
    }
    val borderColor = when (action) {
        TrackerAction.BLOCK -> MaterialTheme.colorScheme.error
        TrackerAction.COOKIE_BLOCK -> MaterialTheme.colorScheme.primary
        TrackerAction.ALLOW -> MaterialTheme.colorScheme.outlineVariant
    }
    val textColor = when (action) {
        TrackerAction.BLOCK -> MaterialTheme.colorScheme.error
        TrackerAction.COOKIE_BLOCK -> MaterialTheme.colorScheme.onSurface
        TrackerAction.ALLOW -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            style = FirefoxTheme.typography.caption,
            fontWeight = FontWeight.Medium,
            color = textColor,
            maxLines = 1,
        )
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

@PreviewLightDark
@Composable
private fun TrackersBlockedPanelPreview() {
    FirefoxTheme {
        Column(
            modifier = Modifier
                .background(color = MaterialTheme.colorScheme.surface),
        ) {
            TrackerCategoryDetailsPanel(
                title = "Example",
                detailedTrackerCategory = TrackingProtectionCategory.CROSS_SITE_TRACKING_COOKIES,
                bucketedTrackers = TrackerBuckets(),
                onBackButtonClick = {},
            )
        }
    }
}
