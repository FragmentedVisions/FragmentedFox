/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.settings.trackingprotection

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.mozilla.fenix.R
import org.mozilla.fenix.trackingprotection.adaptive.AdaptiveBlockerState
import org.mozilla.fenix.trackingprotection.adaptive.AdaptiveTrackerBlockerStorage
import org.mozilla.fenix.trackingprotection.adaptive.AdaptiveTrackerCategory
import org.mozilla.fenix.trackingprotection.adaptive.GhostActivityEntry
import org.mozilla.fenix.trackingprotection.adaptive.GhostActivityType
import org.mozilla.fenix.trackingprotection.adaptive.LearnedTrackerEntry
import org.mozilla.fenix.trackingprotection.adaptive.TrackerAction
import mozilla.components.ui.icons.R as iconsR

internal data class GhostEngineState(
    val enabled: Boolean,
    val cookieIsolation: Boolean,
    val fingerprintingProtection: Boolean,
    val bounceTrackingProtection: Boolean,
    val cookieBannerReject: Boolean,
    val globalPrivacyControl: Boolean,
    val webrtcStrictProtection: Boolean,
)

@Composable
internal fun AdaptiveTrackerBlockerScreen(
    state: AdaptiveBlockerState,
    ghostEngineState: GhostEngineState,
    siteExceptions: Set<String>,
    onEnabledChange: (Boolean) -> Unit,
    onCookieIsolationChange: (Boolean) -> Unit,
    onFingerprintingProtectionChange: (Boolean) -> Unit,
    onBounceTrackingProtectionChange: (Boolean) -> Unit,
    onCookieBannerRejectChange: (Boolean) -> Unit,
    onGlobalPrivacyControlChange: (Boolean) -> Unit,
    onWebrtcStrictProtectionChange: (Boolean) -> Unit,
    onLearningEnabledChange: (Boolean) -> Unit,
    onStrictModeChange: (Boolean) -> Unit,
    onStripLinkTrackersChange: (Boolean) -> Unit,
    onCnameUncloakingChange: (Boolean) -> Unit,
    onUseSurrogatesChange: (Boolean) -> Unit,
    onStripFirstPartyCookiesChange: (Boolean) -> Unit,
    onBlockThirdPartyBeaconsChange: (Boolean) -> Unit,
    onStripCrossSiteReferrersChange: (Boolean) -> Unit,
    onLockdownModeChange: (Boolean) -> Unit,
    onAutoLockdownChange: (Boolean) -> Unit,
    onRemoveQuarantinedHost: (String) -> Unit,
    onClearQuarantinedHosts: () -> Unit,
    onRemoveCompatibilitySite: (String) -> Unit,
    fppExemptSites: Set<String>,
    onRemoveFppExemptSite: (String) -> Unit,
    onRemoveSiteDomainOverride: (String, String) -> Unit,
    onSetOverride: (String, TrackerAction) -> Unit,
    onSetSiteDomainOverride: (String, String, TrackerAction) -> Unit,
    onRemoveOverride: (String) -> Unit,
    activityLog: List<GhostActivityEntry>,
    onClearActivityLog: () -> Unit,
    onRemoveSiteException: (String) -> Unit,
    onResetLearned: () -> Unit,
    onExportRules: () -> Unit,
    onImportRules: () -> Unit,
    snackbarHostState: SnackbarHostState,
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedRule by remember { mutableStateOf<LearnedTrackerEntry?>(null) }
    var selectedActivity by remember { mutableStateOf<GhostActivityEntry?>(null) }
    var activityFilter by remember { mutableStateOf(ActivityFilter.ALL) }
    var activityExpanded by remember { mutableStateOf(false) }
    var showAddRuleDialog by remember { mutableStateOf(false) }
    var showResetDialog by remember { mutableStateOf(false) }

    val filteredRules = remember(state.learnedTrackers, searchQuery) {
        val query = searchQuery.trim().lowercase()
        if (query.isEmpty()) {
            state.learnedTrackers
        } else {
            state.learnedTrackers.filter { it.domain.contains(query, ignoreCase = true) }
        }
    }
    val sortedExceptions = remember(siteExceptions) {
        siteExceptions.sorted()
    }
    val sortedCompatSites = remember(state.compatibilitySites) {
        state.compatibilitySites.sorted()
    }
    val sortedFppExempt = remember(fppExemptSites) {
        fppExemptSites.sorted()
    }
    val sortedSiteOverrides = remember(state.siteOverrides) {
        buildList {
            for ((siteHost, domainMap) in state.siteOverrides.toSortedMap()) {
                for ((domain, action) in domainMap.toSortedMap()) {
                    add(Triple(siteHost, domain, action))
                }
            }
        }
    }
    val sortedQuarantined = remember(state.quarantinedHosts) {
        state.quarantinedHosts.sorted()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (ghostEngineState.enabled && state.enabled && state.lockdownModeActive) {
                item(key = "lockdown_active") {
                    LockdownActiveCard(
                        triggerHost = state.lockdownTriggerHost,
                        blockedCount = state.lockdownBlockedCount,
                        onExitClick = { onLockdownModeChange(false) },
                    )
                }
            }

            item(key = "overview") {
                OverviewCard(state = state, enabled = ghostEngineState.enabled && state.enabled)
            }

            item(key = "master_toggle") {
                CardContainer {
                    SwitchRow(
                        title = stringResource(R.string.adaptive_tracker_enable_title),
                        summary = stringResource(R.string.adaptive_tracker_enable_summary),
                        checked = ghostEngineState.enabled,
                        enabled = true,
                        onCheckedChange = onEnabledChange,
                    )
                }
            }

            item(key = "ghost_engine_header") {
                Text(
                    text = stringResource(R.string.adaptive_tracker_engine_section_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            item(key = "ghost_engine_controls") {
                GhostEngineCard(
                    state = ghostEngineState,
                    onCookieIsolationChange = onCookieIsolationChange,
                    onFingerprintingProtectionChange = onFingerprintingProtectionChange,
                    onBounceTrackingProtectionChange = onBounceTrackingProtectionChange,
                    onCookieBannerRejectChange = onCookieBannerRejectChange,
                    onGlobalPrivacyControlChange = onGlobalPrivacyControlChange,
                    onWebrtcStrictProtectionChange = onWebrtcStrictProtectionChange,
                )
            }

            item(key = "adaptive_header") {
                Text(
                    text = stringResource(R.string.adaptive_tracker_adaptive_section_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            item(key = "controls") {
                AdaptiveControlsCard(
                    state = state,
                    masterEnabled = ghostEngineState.enabled,
                    onLearningEnabledChange = onLearningEnabledChange,
                    onStrictModeChange = onStrictModeChange,
                    onStripLinkTrackersChange = onStripLinkTrackersChange,
                    onCnameUncloakingChange = onCnameUncloakingChange,
                    onUseSurrogatesChange = onUseSurrogatesChange,
                    onStripFirstPartyCookiesChange = onStripFirstPartyCookiesChange,
                    onBlockThirdPartyBeaconsChange = onBlockThirdPartyBeaconsChange,
                    onStripCrossSiteReferrersChange = onStripCrossSiteReferrersChange,
                    onLockdownModeChange = onLockdownModeChange,
                    onAutoLockdownChange = onAutoLockdownChange,
                )
            }

            item(key = "live_activity_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(
                            R.string.adaptive_tracker_activity_header,
                            activityLog.size,
                        ),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    if (activityLog.isNotEmpty()) {
                        TextButton(onClick = onClearActivityLog) {
                            Text(
                                text = stringResource(R.string.adaptive_tracker_activity_clear),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }

            item(key = "live_activity_card") {
                LiveActivityCard(
                    entries = activityLog,
                    selectedFilter = activityFilter,
                    expanded = activityExpanded,
                    onFilterSelected = { activityFilter = it },
                    onToggleExpanded = { activityExpanded = !activityExpanded },
                    onEntryClick = { entry ->
                        if (isRuleEditableActivity(entry.type) && entry.targetDomain.isNotEmpty()) {
                            selectedActivity = entry
                        }
                    },
                )
            }

            if (sortedQuarantined.isNotEmpty()) {
                item(key = "quarantine_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(
                                R.string.adaptive_tracker_quarantine_header,
                                sortedQuarantined.size,
                            ),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.error,
                        )
                        TextButton(onClick = onClearQuarantinedHosts) {
                            Text(
                                text = stringResource(R.string.adaptive_tracker_quarantine_clear_all),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
                item(key = "quarantine_card") {
                    CardContainer {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            sortedQuarantined.forEachIndexed { index, host ->
                                if (index > 0) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = host,
                                        modifier = Modifier.weight(1f),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    IconButton(onClick = { onRemoveQuarantinedHost(host) }) {
                                        Icon(
                                            painter = painterResource(iconsR.drawable.mozac_ic_cross_24),
                                            contentDescription = stringResource(R.string.adaptive_tracker_quarantine_remove),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (sortedExceptions.isNotEmpty()) {
                item(key = "exceptions_header") {
                    Text(
                        text = stringResource(R.string.adaptive_tracker_exceptions_header),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                item(key = "exceptions_card") {
                    CardContainer {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            sortedExceptions.forEachIndexed { index, host ->
                                if (index > 0) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = host,
                                        modifier = Modifier.weight(1f),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    IconButton(onClick = { onRemoveSiteException(host) }) {
                                        Icon(
                                            painter = painterResource(iconsR.drawable.mozac_ic_cross_24),
                                            contentDescription = stringResource(R.string.adaptive_tracker_remove_exception),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (sortedCompatSites.isNotEmpty()) {
                item(key = "compat_sites_header") {
                    Text(
                        text = stringResource(
                            R.string.adaptive_tracker_compat_sites_header,
                            sortedCompatSites.size,
                        ),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                item(key = "compat_sites_card") {
                    CardContainer {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            sortedCompatSites.forEachIndexed { index, host ->
                                if (index > 0) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = host,
                                        modifier = Modifier.weight(1f),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    IconButton(onClick = { onRemoveCompatibilitySite(host) }) {
                                        Icon(
                                            painter = painterResource(iconsR.drawable.mozac_ic_cross_24),
                                            contentDescription = stringResource(R.string.adaptive_tracker_compat_site_remove),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (sortedFppExempt.isNotEmpty()) {
                item(key = "fpp_exempt_header") {
                    Text(
                        text = stringResource(
                            R.string.adaptive_tracker_fpp_exempt_header,
                            sortedFppExempt.size,
                        ),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                item(key = "fpp_exempt_card") {
                    CardContainer {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            sortedFppExempt.forEachIndexed { index, domain ->
                                if (index > 0) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = domain,
                                        modifier = Modifier.weight(1f),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    IconButton(onClick = { onRemoveFppExemptSite(domain) }) {
                                        Icon(
                                            painter = painterResource(iconsR.drawable.mozac_ic_cross_24),
                                            contentDescription = stringResource(R.string.adaptive_tracker_fpp_exempt_remove),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (sortedSiteOverrides.isNotEmpty()) {
                item(key = "site_overrides_header") {
                    Text(
                        text = stringResource(
                            R.string.adaptive_tracker_site_rules_header,
                            sortedSiteOverrides.size,
                        ),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                item(key = "site_overrides_card") {
                    CardContainer {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            sortedSiteOverrides.forEachIndexed { index, (siteHost, domain, action) ->
                                if (index > 0) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = domain,
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = stringResource(R.string.adaptive_tracker_site_rule_subtitle, siteHost),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    ActionPill(action = action)
                                    IconButton(onClick = { onRemoveSiteDomainOverride(siteHost, domain) }) {
                                        Icon(
                                            painter = painterResource(iconsR.drawable.mozac_ic_cross_24),
                                            contentDescription = stringResource(R.string.adaptive_tracker_site_rule_remove),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item(key = "rules_header") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(
                                R.string.adaptive_tracker_rules_header,
                                state.learnedTrackers.size,
                            ),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        OutlinedButton(
                            onClick = { showResetDialog = true },
                            enabled = state.learnedTrackers.any { !it.isUserOverride } || state.sightingDomainCount > 0,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.onSurface,
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.adaptive_tracker_reset_button),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = { showAddRuleDialog = true },
                            modifier = Modifier.weight(1f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.onSurface,
                            ),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.adaptive_tracker_add_rule),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        OutlinedButton(
                            onClick = onExportRules,
                            modifier = Modifier.weight(1f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.onSurface,
                            ),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.adaptive_tracker_export),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        OutlinedButton(
                            onClick = onImportRules,
                            modifier = Modifier.weight(1f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.onSurface,
                            ),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.adaptive_tracker_import),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    if (state.learnedTrackers.isNotEmpty()) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            placeholder = {
                                Text(stringResource(R.string.adaptive_tracker_search_hint))
                            },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(
                                            painter = painterResource(iconsR.drawable.mozac_ic_cross_24),
                                            contentDescription = stringResource(R.string.adaptive_tracker_clear_search),
                                        )
                                    }
                                }
                            },
                        )
                    }
                }
            }

            if (filteredRules.isEmpty()) {
                item(key = "rules_empty") {
                    CardContainer {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = stringResource(
                                    if (searchQuery.isBlank()) {
                                        R.string.adaptive_tracker_empty_title
                                    } else {
                                        R.string.adaptive_tracker_search_empty
                                    },
                                ),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            if (searchQuery.isBlank()) {
                                Text(
                                    text = stringResource(
                                        R.string.adaptive_tracker_empty_description,
                                        state.sightingDomainCount,
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            } else {
                items(
                    items = filteredRules,
                    key = { it.domain },
                ) { rule ->
                    LearnedRuleRow(
                        rule = rule,
                        onClick = { selectedRule = rule },
                    )
                }
            }

            item(key = "privacy_note") {
                PrivacyNoteCard(cookieOnlyProtectedCount = state.cookieOnlyProtectedCount)
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(56.dp))
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(16.dp),
        )
    }

    selectedRule?.let { rule ->
        RuleOverrideDialog(
            rule = rule,
            onDismiss = { selectedRule = null },
            onSelectAction = { action ->
                onSetOverride(rule.domain, action)
                selectedRule = null
            },
            onRemoveOverride = {
                onRemoveOverride(rule.domain)
                selectedRule = null
            },
        )
    }

    selectedActivity?.let { entry ->
        ActivityRuleDialog(
            entry = entry,
            onDismiss = { selectedActivity = null },
            onSelectAction = { action, siteScoped ->
                if (siteScoped && entry.pageHost.isNotEmpty()) {
                    onSetSiteDomainOverride(entry.pageHost, entry.targetDomain, action)
                } else {
                    onSetOverride(entry.targetDomain, action)
                }
                selectedActivity = null
            },
        )
    }

    if (showAddRuleDialog) {
        AddCustomRuleDialog(
            onDismiss = { showAddRuleDialog = false },
            onAddRule = { domain, action ->
                onSetOverride(domain, action)
                showAddRuleDialog = false
            },
        )
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = {
                Text(stringResource(R.string.adaptive_tracker_reset_dialog_title))
            },
            text = {
                Text(stringResource(R.string.adaptive_tracker_reset_dialog_body))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onResetLearned()
                        showResetDialog = false
                    },
                ) {
                    Text(
                        text = stringResource(R.string.adaptive_tracker_reset_confirm),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text(stringResource(R.string.adaptive_tracker_cancel))
                }
            },
        )
    }
}

@Composable
private fun OverviewCard(
    state: AdaptiveBlockerState,
    enabled: Boolean,
) {
    CardContainer {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    painter = painterResource(iconsR.drawable.mozac_ic_shield_checkmark_24),
                    contentDescription = null,
                    modifier = Modifier.size(28.dp),
                    tint = if (enabled) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.adaptive_tracker_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.adaptive_tracker_description),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                StatColumn(
                    value = state.seedTrackerCount.toString(),
                    label = stringResource(R.string.adaptive_tracker_stat_seed),
                    modifier = Modifier.weight(1f),
                )
                StatColumn(
                    value = state.learnedTrackers.count { !it.isUserOverride }.toString(),
                    label = stringResource(R.string.adaptive_tracker_stat_learned),
                    modifier = Modifier.weight(1f),
                )
                StatColumn(
                    value = state.weeklyBlockedCount.toString(),
                    label = stringResource(R.string.adaptive_tracker_stat_week),
                    modifier = Modifier.weight(1f),
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                StatColumn(
                    value = state.seedBlockedCount.toString(),
                    label = stringResource(R.string.adaptive_tracker_stat_seed_blocks),
                    modifier = Modifier.weight(1f),
                )
                StatColumn(
                    value = state.learnedBlockedCount.toString(),
                    label = stringResource(R.string.adaptive_tracker_stat_learned_blocks),
                    modifier = Modifier.weight(1f),
                )
                StatColumn(
                    value = state.linksCleanedCount.toString(),
                    label = stringResource(R.string.adaptive_tracker_stat_links_cleaned),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun StatColumn(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun LockdownActiveCard(
    triggerHost: String?,
    blockedCount: Long,
    onExitClick: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceBright,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    painter = painterResource(iconsR.drawable.mozac_ic_shield_exclamation_mark_24),
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                    tint = MaterialTheme.colorScheme.error,
                )
                Text(
                    text = stringResource(R.string.adaptive_tracker_lockdown_banner_title),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Text(
                text = stringResource(R.string.adaptive_tracker_lockdown_banner_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!triggerHost.isNullOrBlank()) {
                Text(
                    text = stringResource(R.string.adaptive_tracker_lockdown_trigger, triggerHost),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            if (blockedCount > 0L) {
                Text(
                    text = stringResource(R.string.adaptive_tracker_lockdown_blocks, blockedCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                OutlinedButton(
                    onClick = onExitClick,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                ) {
                    Text(text = stringResource(R.string.adaptive_tracker_lockdown_exit))
                }
            }
        }
    }
}

@Composable
private fun GhostEngineCard(
    state: GhostEngineState,
    onCookieIsolationChange: (Boolean) -> Unit,
    onFingerprintingProtectionChange: (Boolean) -> Unit,
    onBounceTrackingProtectionChange: (Boolean) -> Unit,
    onCookieBannerRejectChange: (Boolean) -> Unit,
    onGlobalPrivacyControlChange: (Boolean) -> Unit,
    onWebrtcStrictProtectionChange: (Boolean) -> Unit,
) {
    CardContainer {
        Column(modifier = Modifier.fillMaxWidth()) {
            SwitchRow(
                title = stringResource(R.string.adaptive_tracker_engine_cookies_title),
                summary = stringResource(R.string.adaptive_tracker_engine_cookies_summary),
                checked = state.cookieIsolation,
                enabled = state.enabled,
                onCheckedChange = onCookieIsolationChange,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SwitchRow(
                title = stringResource(R.string.adaptive_tracker_engine_fingerprinting_title),
                summary = stringResource(R.string.adaptive_tracker_engine_fingerprinting_summary),
                checked = state.fingerprintingProtection,
                enabled = state.enabled,
                onCheckedChange = onFingerprintingProtectionChange,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SwitchRow(
                title = stringResource(R.string.adaptive_tracker_engine_bounce_title),
                summary = stringResource(R.string.adaptive_tracker_engine_bounce_summary),
                checked = state.bounceTrackingProtection,
                enabled = state.enabled,
                onCheckedChange = onBounceTrackingProtectionChange,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SwitchRow(
                title = stringResource(R.string.adaptive_tracker_engine_cookie_banners_title),
                summary = stringResource(R.string.adaptive_tracker_engine_cookie_banners_summary),
                checked = state.cookieBannerReject,
                enabled = state.enabled,
                onCheckedChange = onCookieBannerRejectChange,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SwitchRow(
                title = stringResource(R.string.adaptive_tracker_engine_gpc_title),
                summary = stringResource(R.string.adaptive_tracker_engine_gpc_summary),
                checked = state.globalPrivacyControl,
                enabled = state.enabled,
                onCheckedChange = onGlobalPrivacyControlChange,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SwitchRow(
                title = stringResource(R.string.adaptive_tracker_engine_webrtc_title),
                summary = stringResource(R.string.adaptive_tracker_engine_webrtc_summary),
                checked = state.webrtcStrictProtection,
                enabled = state.enabled,
                onCheckedChange = onWebrtcStrictProtectionChange,
            )
        }
    }
}

@Composable
private fun AdaptiveControlsCard(
    state: AdaptiveBlockerState,
    masterEnabled: Boolean,
    onLearningEnabledChange: (Boolean) -> Unit,
    onStrictModeChange: (Boolean) -> Unit,
    onStripLinkTrackersChange: (Boolean) -> Unit,
    onCnameUncloakingChange: (Boolean) -> Unit,
    onUseSurrogatesChange: (Boolean) -> Unit,
    onStripFirstPartyCookiesChange: (Boolean) -> Unit,
    onBlockThirdPartyBeaconsChange: (Boolean) -> Unit,
    onStripCrossSiteReferrersChange: (Boolean) -> Unit,
    onLockdownModeChange: (Boolean) -> Unit,
    onAutoLockdownChange: (Boolean) -> Unit,
) {
    val active = masterEnabled && state.enabled
    CardContainer {
        Column(modifier = Modifier.fillMaxWidth()) {
            SwitchRow(
                title = stringResource(R.string.adaptive_tracker_learning_title),
                summary = stringResource(R.string.adaptive_tracker_learning_summary),
                checked = state.learningEnabled,
                enabled = active,
                onCheckedChange = onLearningEnabledChange,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SwitchRow(
                title = stringResource(R.string.adaptive_tracker_strict_title),
                summary = stringResource(R.string.adaptive_tracker_strict_summary),
                checked = state.strictMode,
                enabled = active && state.learningEnabled,
                onCheckedChange = onStrictModeChange,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SwitchRow(
                title = stringResource(R.string.adaptive_tracker_strip_links_title),
                summary = stringResource(R.string.adaptive_tracker_strip_links_summary),
                checked = state.stripLinkTrackers,
                enabled = active,
                onCheckedChange = onStripLinkTrackersChange,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SwitchRow(
                title = stringResource(R.string.adaptive_tracker_cname_title),
                summary = stringResource(R.string.adaptive_tracker_cname_summary),
                checked = state.cnameUncloaking,
                enabled = active,
                onCheckedChange = onCnameUncloakingChange,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SwitchRow(
                title = stringResource(R.string.adaptive_tracker_surrogates_title),
                summary = stringResource(R.string.adaptive_tracker_surrogates_summary),
                checked = state.useSurrogates,
                enabled = active,
                onCheckedChange = onUseSurrogatesChange,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SwitchRow(
                title = stringResource(R.string.adaptive_tracker_fp_cookies_title),
                summary = stringResource(R.string.adaptive_tracker_fp_cookies_summary),
                checked = state.stripFirstPartyTrackingCookies,
                enabled = active,
                onCheckedChange = onStripFirstPartyCookiesChange,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SwitchRow(
                title = stringResource(R.string.adaptive_tracker_beacons_title),
                summary = stringResource(R.string.adaptive_tracker_beacons_summary),
                checked = state.blockThirdPartyBeacons,
                enabled = active,
                onCheckedChange = onBlockThirdPartyBeaconsChange,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SwitchRow(
                title = stringResource(R.string.adaptive_tracker_strict_referer_title),
                summary = stringResource(R.string.adaptive_tracker_strict_referer_summary),
                checked = state.stripCrossSiteReferrers,
                enabled = active,
                onCheckedChange = onStripCrossSiteReferrersChange,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SwitchRow(
                title = stringResource(R.string.adaptive_tracker_lockdown_switch_title),
                summary = stringResource(R.string.adaptive_tracker_lockdown_switch_summary),
                checked = state.lockdownModeActive,
                enabled = active,
                onCheckedChange = onLockdownModeChange,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SwitchRow(
                title = stringResource(R.string.adaptive_tracker_auto_lockdown_title),
                summary = stringResource(R.string.adaptive_tracker_auto_lockdown_summary),
                checked = state.autoLockdownOnRedShield,
                enabled = active,
                onCheckedChange = onAutoLockdownChange,
            )
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    summary: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            Text(
                text = summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
        )
    }
}

@Composable
private fun PrivacyNoteCard(cookieOnlyProtectedCount: Int) {
    CardContainer {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = stringResource(R.string.adaptive_tracker_privacy_note_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.adaptive_tracker_privacy_note_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(
                    R.string.adaptive_tracker_privacy_note_aging,
                    cookieOnlyProtectedCount,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun LearnedRuleRow(
    rule: LearnedTrackerEntry,
    onClick: () -> Unit,
) {
    CardContainer {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = rule.domain,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val subtitle = if (rule.isUserOverride) {
                    stringResource(R.string.adaptive_tracker_rule_custom_override)
                } else {
                    stringResource(
                        R.string.adaptive_tracker_rule_subtitle,
                        categoryLabel(rule.category),
                        rule.distinctSites,
                    )
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            ActionPill(action = rule.action)
        }
    }
}

@Composable
private fun ActionPill(action: TrackerAction) {
    val label = actionLabel(action)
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
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = textColor,
        )
    }
}

@Composable
private fun AddCustomRuleDialog(
    onDismiss: () -> Unit,
    onAddRule: (String, TrackerAction) -> Unit,
) {
    var domainInput by remember { mutableStateOf("") }
    var selectedAction by remember { mutableStateOf(TrackerAction.BLOCK) }
    var showInvalidError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(R.string.adaptive_tracker_add_rule_title))
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = domainInput,
                    onValueChange = {
                        domainInput = it
                        if (showInvalidError) {
                            showInvalidError = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    isError = showInvalidError,
                    shape = RoundedCornerShape(12.dp),
                    placeholder = {
                        Text(stringResource(R.string.adaptive_tracker_add_rule_hint))
                    },
                    supportingText = if (showInvalidError) {
                        { Text(stringResource(R.string.adaptive_tracker_add_rule_invalid)) }
                    } else {
                        null
                    },
                )
                Text(
                    text = stringResource(R.string.adaptive_tracker_add_rule_action),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TrackerAction.entries.forEach { action ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedAction = action }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = selectedAction == action,
                            onClick = { selectedAction = action },
                        )
                        Text(
                            text = actionLabel(action),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val cleaned = AdaptiveTrackerBlockerStorage.extractDomain(domainInput)
                    if (AdaptiveTrackerBlockerStorage.isValidDomain(cleaned)) {
                        onAddRule(cleaned, selectedAction)
                    } else {
                        showInvalidError = true
                    }
                },
            ) {
                Text(stringResource(R.string.adaptive_tracker_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.adaptive_tracker_cancel))
            }
        },
    )
}

@Composable
private fun RuleOverrideDialog(
    rule: LearnedTrackerEntry,
    onDismiss: () -> Unit,
    onSelectAction: (TrackerAction) -> Unit,
    onRemoveOverride: () -> Unit,
) {
    var pendingAction by remember(rule.domain) { mutableStateOf(rule.action) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = rule.domain,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                TrackerAction.entries.forEach { action ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { pendingAction = action }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = pendingAction == action,
                            onClick = { pendingAction = action },
                        )
                        Text(
                            text = actionLabel(action),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSelectAction(pendingAction) }) {
                Text(stringResource(R.string.adaptive_tracker_save))
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (rule.isUserOverride) {
                    TextButton(onClick = onRemoveOverride) {
                        Text(stringResource(R.string.adaptive_tracker_remove_override))
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.adaptive_tracker_cancel))
                }
            }
        },
    )
}

@Composable
private fun CardContainer(content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceBright,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        content = content,
    )
}

@Composable
private fun actionLabel(action: TrackerAction): String = when (action) {
    TrackerAction.ALLOW -> stringResource(R.string.adaptive_tracker_action_allow)
    TrackerAction.COOKIE_BLOCK -> stringResource(R.string.adaptive_tracker_action_cookie_block)
    TrackerAction.BLOCK -> stringResource(R.string.adaptive_tracker_action_block)
}

@Composable
private fun categoryLabel(category: AdaptiveTrackerCategory): String = when (category) {
    AdaptiveTrackerCategory.TRACKING_CONTENT -> stringResource(R.string.adaptive_tracker_category_content)
    AdaptiveTrackerCategory.CROSS_SITE_TRACKING_COOKIES -> stringResource(R.string.adaptive_tracker_category_cookies)
    AdaptiveTrackerCategory.SOCIAL_MEDIA_TRACKERS -> stringResource(R.string.adaptive_tracker_category_social)
    AdaptiveTrackerCategory.FINGERPRINTERS -> stringResource(R.string.adaptive_tracker_category_fingerprinters)
    AdaptiveTrackerCategory.CRYPTOMINERS -> stringResource(R.string.adaptive_tracker_category_cryptominers)
}

private enum class ActivityFilter {
    ALL,
    BLOCKED,
    COOKIES,
    LINKS,
}

private const val DEFAULT_VISIBLE_ACTIVITY_COUNT = 10

private fun isRuleEditableActivity(type: GhostActivityType): Boolean = when (type) {
    GhostActivityType.BLOCKED,
    GhostActivityType.COOKIE_STRIPPED,
    GhostActivityType.SURROGATE,
    GhostActivityType.CNAME_UNCLOAKED,
    GhostActivityType.LOCKDOWN_BLOCKED,
    -> true
    GhostActivityType.REDIRECT_UNWRAPPED,
    GhostActivityType.LINK_CLEANED,
    -> false
}

private fun matchesActivityFilter(entry: GhostActivityEntry, filter: ActivityFilter): Boolean = when (filter) {
    ActivityFilter.ALL -> true
    ActivityFilter.BLOCKED -> entry.type == GhostActivityType.BLOCKED ||
        entry.type == GhostActivityType.SURROGATE ||
        entry.type == GhostActivityType.CNAME_UNCLOAKED ||
        entry.type == GhostActivityType.LOCKDOWN_BLOCKED
    ActivityFilter.COOKIES -> entry.type == GhostActivityType.COOKIE_STRIPPED
    ActivityFilter.LINKS -> entry.type == GhostActivityType.LINK_CLEANED ||
        entry.type == GhostActivityType.REDIRECT_UNWRAPPED
}

@Composable
private fun LiveActivityCard(
    entries: List<GhostActivityEntry>,
    selectedFilter: ActivityFilter,
    expanded: Boolean,
    onFilterSelected: (ActivityFilter) -> Unit,
    onToggleExpanded: () -> Unit,
    onEntryClick: (GhostActivityEntry) -> Unit,
) {
    val filtered = remember(entries, selectedFilter) {
        entries.filter { matchesActivityFilter(it, selectedFilter) }
    }
    val visibleEntries = if (expanded || filtered.size <= DEFAULT_VISIBLE_ACTIVITY_COUNT) {
        filtered
    } else {
        filtered.take(DEFAULT_VISIBLE_ACTIVITY_COUNT)
    }

    CardContainer {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ActivityFilter.entries.forEach { filter ->
                    val label = when (filter) {
                        ActivityFilter.ALL -> stringResource(R.string.adaptive_tracker_activity_filter_all)
                        ActivityFilter.BLOCKED -> stringResource(R.string.adaptive_tracker_activity_filter_blocked)
                        ActivityFilter.COOKIES -> stringResource(R.string.adaptive_tracker_activity_filter_cookies)
                        ActivityFilter.LINKS -> stringResource(R.string.adaptive_tracker_activity_filter_links)
                    }
                    FilterChip(
                        selected = selectedFilter == filter,
                        onClick = { onFilterSelected(filter) },
                        label = { Text(text = label, style = MaterialTheme.typography.labelSmall) },
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            if (filtered.isEmpty()) {
                Text(
                    text = stringResource(R.string.adaptive_tracker_activity_empty),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                visibleEntries.forEachIndexed { index, entry ->
                    if (index > 0) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                    val editable = isRuleEditableActivity(entry.type) && entry.targetDomain.isNotEmpty()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = editable) { onEntryClick(entry) }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = entry.targetDomain.ifEmpty {
                                    stringResource(R.string.adaptive_tracker_activity_unknown_host)
                                },
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(modifier = Modifier.size(8.dp))
                            Text(
                                text = formatRelativeTime(entry.timestampMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            val badgeColors = when (entry.type) {
                                GhostActivityType.LOCKDOWN_BLOCKED ->
                                    MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
                                GhostActivityType.CNAME_UNCLOAKED,
                                GhostActivityType.BLOCKED,
                                GhostActivityType.SURROGATE,
                                -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
                                GhostActivityType.COOKIE_STRIPPED,
                                GhostActivityType.REDIRECT_UNWRAPPED,
                                GhostActivityType.LINK_CLEANED,
                                -> MaterialTheme.colorScheme.surfaceContainerHighest to MaterialTheme.colorScheme.onSurface
                            }
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = badgeColors.first,
                            ) {
                                Text(
                                    text = activityTypeLabel(entry.type),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = badgeColors.second,
                                )
                            }
                            if (entry.pageHost.isNotEmpty() && entry.pageHost != entry.targetDomain) {
                                Text(
                                    text = stringResource(
                                        R.string.adaptive_tracker_activity_on_host,
                                        entry.pageHost,
                                    ),
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                if (filtered.size > DEFAULT_VISIBLE_ACTIVITY_COUNT) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    TextButton(
                        onClick = onToggleExpanded,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = if (expanded) {
                                stringResource(R.string.adaptive_tracker_activity_show_less)
                            } else {
                                stringResource(R.string.adaptive_tracker_activity_show_all, filtered.size)
                            },
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ActivityRuleDialog(
    entry: GhostActivityEntry,
    onDismiss: () -> Unit,
    onSelectAction: (TrackerAction, Boolean) -> Unit,
) {
    var pendingAction by remember(entry.id) { mutableStateOf(entry.action) }
    var siteScoped by remember(entry.id) { mutableStateOf(entry.pageHost.isNotEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = entry.targetDomain,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (entry.pageHost.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = siteScoped,
                            onClick = { siteScoped = true },
                            label = {
                                Text(
                                    text = stringResource(R.string.adaptive_tracker_scope_this_site),
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            },
                        )
                        FilterChip(
                            selected = !siteScoped,
                            onClick = { siteScoped = false },
                            label = {
                                Text(
                                    text = stringResource(R.string.adaptive_tracker_scope_all_sites),
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            },
                        )
                    }
                }
                TrackerAction.entries.forEach { action ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { pendingAction = action }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = pendingAction == action,
                            onClick = { pendingAction = action },
                        )
                        Text(
                            text = actionLabel(action),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSelectAction(pendingAction, siteScoped) }) {
                Text(stringResource(R.string.adaptive_tracker_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.adaptive_tracker_cancel))
            }
        },
    )
}

@Composable
private fun activityTypeLabel(type: GhostActivityType): String = when (type) {
    GhostActivityType.BLOCKED -> stringResource(R.string.adaptive_tracker_activity_type_blocked)
    GhostActivityType.COOKIE_STRIPPED -> stringResource(R.string.adaptive_tracker_activity_type_cookie)
    GhostActivityType.SURROGATE -> stringResource(R.string.adaptive_tracker_activity_type_surrogate)
    GhostActivityType.CNAME_UNCLOAKED -> stringResource(R.string.adaptive_tracker_activity_type_cname)
    GhostActivityType.REDIRECT_UNWRAPPED -> stringResource(R.string.adaptive_tracker_activity_type_redirect)
    GhostActivityType.LINK_CLEANED -> stringResource(R.string.adaptive_tracker_activity_type_link)
    GhostActivityType.LOCKDOWN_BLOCKED -> stringResource(R.string.adaptive_tracker_activity_type_lockdown)
}

@Composable
private fun formatRelativeTime(timestampMs: Long): String {
    val diffSec = ((System.currentTimeMillis() - timestampMs) / 1000L).coerceAtLeast(0L)
    return when {
        diffSec < 60L -> stringResource(R.string.adaptive_tracker_activity_just_now)
        diffSec < 3600L -> stringResource(R.string.adaptive_tracker_activity_minutes_ago, (diffSec / 60L).toInt())
        else -> stringResource(R.string.adaptive_tracker_activity_hours_ago, (diffSec / 3600L).toInt())
    }
}
