/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.settings.trustpanel.ui

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import mozilla.components.compose.base.menu.DropdownMenu
import mozilla.components.compose.base.menu.MenuItem.CheckableItem
import mozilla.components.compose.base.text.Text
import mozilla.components.compose.base.text.value
import mozilla.components.support.utils.CertificateUtils
import org.mozilla.fenix.R
import org.mozilla.fenix.components.menu.compose.MenuBadgeItem
import org.mozilla.fenix.components.menu.compose.MenuGroup
import org.mozilla.fenix.components.menu.compose.MenuItem
import org.mozilla.fenix.components.menu.compose.MenuItemState
import org.mozilla.fenix.components.menu.compose.MenuScaffold
import org.mozilla.fenix.components.menu.compose.MenuTextItem
import org.mozilla.fenix.settings.PhoneFeature
import org.mozilla.fenix.settings.trustpanel.store.AutoplayValue
import org.mozilla.fenix.settings.trustpanel.store.WebsiteInfoState
import org.mozilla.fenix.settings.trustpanel.store.WebsitePermission
import org.mozilla.fenix.theme.FirefoxTheme
import mozilla.components.ui.icons.R as iconsR

private val PANEL_CARD_SHAPE = RoundedCornerShape(16.dp)
private val PANEL_BADGE_SHAPE = RoundedCornerShape(10.dp)
private val BANNER_BADGE_SHAPE = RoundedCornerShape(12.dp)
private val BANNER_IMAGE_SIZE = 52.dp

private const val DROPDOWN_TEXT_WIDTH_FRACTION = 0.5f

@Suppress("LongParameterList")
@Composable
internal fun ProtectionPanel(
    websiteInfoState: WebsiteInfoState,
    icon: Bitmap?,
    isTrackingProtectionEnabled: Boolean,
    isGlobalTrackingProtectionEnabled: Boolean,
    isLocalPdf: Boolean,
    numberOfTrackersBlocked: Int,
    websitePermissions: List<WebsitePermission>,
    onTrackerBlockedMenuClick: () -> Unit,
    onTrackingProtectionToggleClick: () -> Unit,
    onClearSiteDataMenuClick: () -> Unit,
    onPrivacySecuritySettingsClick: () -> Unit,
    onAutoplayValueClick: (AutoplayValue) -> Unit,
    onToggleablePermissionClick: (WebsitePermission.Toggleable) -> Unit,
    onViewCertificateClick: () -> Unit,
    onViewQWACClick: () -> Unit,
    isPrivate: Boolean = false,
    securityIssues: List<String> = emptyList(),
    isSecurityBlocked: Boolean = false,
    hasConnectionSecurityIssues: Boolean = false,
    hasHeavyTrackingWarning: Boolean = false,
    isGhostVisionLockdownActive: Boolean = false,
    canExitGhostVisionLockdown: Boolean = true,
    onExitGhostVisionLockdownClick: () -> Unit = {},
    isCompatibilityModeEnabled: Boolean = false,
    onCompatibilityModeToggleClick: () -> Unit = {},
    showFingerprintingProtectionToggle: Boolean = false,
    isFingerprintingProtectionEnabledForSite: Boolean = true,
    onFingerprintingProtectionToggleClick: () -> Unit = {},
) {
    val isSiteProtectionEnabled = isTrackingProtectionEnabled && isGlobalTrackingProtectionEnabled
    MenuScaffold(
        header = {
            ProtectionPanelHeader(
                websiteInfoState = websiteInfoState,
                icon = icon,
                isPrivate = isPrivate,
            )
        },
    ) {
        TrackingProtectionHeader(
            websiteIsSecured = websiteInfoState.isSecured && !isSecurityBlocked && !hasConnectionSecurityIssues,
            isLocalPdf = isLocalPdf,
            isTrackingProtectionEnabled = isTrackingProtectionEnabled,
            isGlobalTrackingProtectionEnabled = isGlobalTrackingProtectionEnabled,
            numberOfTrackersBlocked = numberOfTrackersBlocked,
            isSecurityBlocked = isSecurityBlocked,
            hasHeavyTrackingWarning = hasHeavyTrackingWarning && !isLocalPdf,
            onTrackerBlockedMenuClick = onTrackerBlockedMenuClick,
        )

        if (isGhostVisionLockdownActive) {
            GhostVisionLockdownBanner(
                canExit = canExitGhostVisionLockdown,
                onExitClick = onExitGhostVisionLockdownClick,
            )
        }

        if (!isLocalPdf) {
            TrackingProtectionMenuGroup(
                isGlobalTrackingProtectionEnabled = isGlobalTrackingProtectionEnabled,
                isSiteProtectionEnabled = isSiteProtectionEnabled,
                onTrackingProtectionToggleClick = onTrackingProtectionToggleClick,
                isCompatibilityModeEnabled = isCompatibilityModeEnabled,
                onCompatibilityModeToggleClick = onCompatibilityModeToggleClick,
                showFingerprintingProtectionToggle = showFingerprintingProtectionToggle,
                isFingerprintingProtectionEnabledForSite = isFingerprintingProtectionEnabledForSite,
                onFingerprintingProtectionToggleClick = onFingerprintingProtectionToggleClick,
            )
        }

        ConnectionSecurityMenuGroup(
            websiteInfoState = websiteInfoState,
            isLocalPdf = isLocalPdf,
            onViewCertificateClick = onViewCertificateClick,
            onViewQWACClick = onViewQWACClick,
            securityIssues = securityIssues,
            isSecurityBlocked = isSecurityBlocked,
        )

        if (!isLocalPdf) {
            MenuGroup {
                MenuItem(
                    label = stringResource(id = R.string.clear_site_data),
                    onClick = onClearSiteDataMenuClick,
                    beforeIconPainter = painterResource(id = iconsR.drawable.mozac_ic_delete_24),
                )
            }
        }

        if (websitePermissions.isNotEmpty()) {
            WebsitePermissionsMenuGroup(
                websitePermissions = websitePermissions,
                onAutoplayValueClick = onAutoplayValueClick,
                onToggleablePermissionClick = onToggleablePermissionClick,
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(PANEL_CARD_SHAPE)
                .background(MaterialTheme.colorScheme.surfaceBright)
                .border(
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                    shape = PANEL_CARD_SHAPE,
                )
                .clickable(onClick = onPrivacySecuritySettingsClick)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .background(
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                        shape = PANEL_BADGE_SHAPE,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(id = iconsR.drawable.mozac_ic_settings_24),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Text(
                text = stringResource(id = R.string.protection_panel_privacy_and_security_settings_2),
                modifier = Modifier.weight(1f),
                style = FirefoxTheme.typography.body1,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )

            Spacer(modifier = Modifier.width(8.dp))

            Icon(
                painter = painterResource(id = iconsR.drawable.mozac_ic_chevron_right_16),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun TrackingProtectionHeader(
    isLocalPdf: Boolean,
    isGlobalTrackingProtectionEnabled: Boolean,
    websiteIsSecured: Boolean,
    isTrackingProtectionEnabled: Boolean,
    numberOfTrackersBlocked: Int,
    isSecurityBlocked: Boolean,
    hasHeavyTrackingWarning: Boolean,
    onTrackerBlockedMenuClick: () -> Unit,
) {
    ProtectionPanelBanner(
        isSecured = websiteIsSecured || isLocalPdf,
        isTrackingProtectionEnabled = isGlobalTrackingProtectionEnabled &&
            (isTrackingProtectionEnabled || isLocalPdf),
        numberOfTrackersBlocked = numberOfTrackersBlocked,
        isSecurityBlocked = isSecurityBlocked,
        hasHeavyTrackingWarning = hasHeavyTrackingWarning,
        onClick = onTrackerBlockedMenuClick.takeIf { numberOfTrackersBlocked > 0 },
    )
}

@Composable
private fun TrackingProtectionMenuGroup(
    isGlobalTrackingProtectionEnabled: Boolean,
    isSiteProtectionEnabled: Boolean,
    onTrackingProtectionToggleClick: () -> Unit,
    isCompatibilityModeEnabled: Boolean = false,
    onCompatibilityModeToggleClick: () -> Unit = {},
    showFingerprintingProtectionToggle: Boolean = false,
    isFingerprintingProtectionEnabledForSite: Boolean = true,
    onFingerprintingProtectionToggleClick: () -> Unit = {},
) {
    MenuGroup {
        TrackingProtectionToggleItem(
            isSiteProtectionEnabled = isSiteProtectionEnabled,
            isGlobalTrackingProtectionEnabled = isGlobalTrackingProtectionEnabled,
            onTrackingProtectionToggleClick = onTrackingProtectionToggleClick,
        )
        if (isSiteProtectionEnabled) {
            MenuBadgeItem(
                label = stringResource(id = R.string.adaptive_tracker_compat_mode_label),
                checked = isCompatibilityModeEnabled,
                description = if (isCompatibilityModeEnabled) {
                    stringResource(id = R.string.adaptive_tracker_compat_mode_on_description)
                } else {
                    stringResource(id = R.string.adaptive_tracker_compat_mode_off_description)
                },
                badgeText = if (isCompatibilityModeEnabled) {
                    stringResource(id = R.string.protection_panel_etp_toggle_on)
                } else {
                    stringResource(id = R.string.protection_panel_etp_toggle_off)
                },
                enabled = true,
                onClick = onCompatibilityModeToggleClick,
            )
            if (showFingerprintingProtectionToggle) {
                MenuBadgeItem(
                    label = stringResource(id = R.string.adaptive_tracker_site_fpp_label),
                    checked = isFingerprintingProtectionEnabledForSite,
                    description = if (isFingerprintingProtectionEnabledForSite) {
                        stringResource(id = R.string.adaptive_tracker_site_fpp_on_description)
                    } else {
                        stringResource(id = R.string.adaptive_tracker_site_fpp_off_description)
                    },
                    badgeText = if (isFingerprintingProtectionEnabledForSite) {
                        stringResource(id = R.string.protection_panel_etp_toggle_on)
                    } else {
                        stringResource(id = R.string.protection_panel_etp_toggle_off)
                    },
                    enabled = true,
                    onClick = onFingerprintingProtectionToggleClick,
                )
            }
        }
        TrackersBlockedMenuItem(
            isSiteProtectionEnabled = isSiteProtectionEnabled,
        )
    }
}

@Composable
private fun TrackingProtectionToggleItem(
    isSiteProtectionEnabled: Boolean,
    isGlobalTrackingProtectionEnabled: Boolean,
    onTrackingProtectionToggleClick: () -> Unit,
) {
    val description = if (isSiteProtectionEnabled) {
        stringResource(id = R.string.protection_panel_etp_toggle_enabled_description_2)
    } else {
        stringResource(id = R.string.protection_panel_etp_toggle_disabled_description_2)
    }
    val badgeText = if (isSiteProtectionEnabled) {
        stringResource(id = R.string.protection_panel_etp_toggle_on)
    } else {
        stringResource(id = R.string.protection_panel_etp_toggle_off)
    }

    MenuBadgeItem(
        label = stringResource(id = R.string.protection_panel_etp_toggle_label),
        checked = isSiteProtectionEnabled,
        description = description,
        badgeText = badgeText,
        enabled = isGlobalTrackingProtectionEnabled,
        onClick = onTrackingProtectionToggleClick,
    )
}

@Composable
private fun TrackersBlockedMenuItem(
    isSiteProtectionEnabled: Boolean,
) {
    if (!isSiteProtectionEnabled) {
        MenuItem(
            label = stringResource(id = R.string.protection_panel_etp_disabled_no_trackers_blocked),
            beforeIconPainter = painterResource(id = iconsR.drawable.mozac_ic_shield_slash_24),
            state = MenuItemState.WARNING,
        )
    }
}

@Composable
private fun ConnectionSecurityMenuGroup(
    websiteInfoState: WebsiteInfoState,
    isLocalPdf: Boolean,
    onViewCertificateClick: () -> Unit,
    onViewQWACClick: () -> Unit,
    securityIssues: List<String> = emptyList(),
    isSecurityBlocked: Boolean = false,
) {
    MenuGroup {
        if (isLocalPdf) {
            MenuItem(
                label = stringResource(id = R.string.connection_security_panel_local_pdf),
                beforeIconPainter = painterResource(id = iconsR.drawable.mozac_ic_save_file_24),
            )
        } else if (isSecurityBlocked) {
            MenuItem(
                label = stringResource(id = R.string.security_blocked_dialog_title),
                beforeIconPainter = painterResource(id = iconsR.drawable.mozac_ic_shield_cross_24),
                state = MenuItemState.WARNING,
            )
        } else if (websiteInfoState.isSecured) {
            MenuItem(
                label = stringResource(id = R.string.connection_security_panel_secure),
                beforeIconPainter = painterResource(id = iconsR.drawable.mozac_ic_lock_24),
                description = CertificateUtils.issuerOrganization(websiteInfoState.certificate)?.let {
                    stringResource(
                        id = R.string.connection_security_panel_verified_by,
                        it,
                    )
                },
                onClick = onViewCertificateClick,
            )
            websiteInfoState.qwac?.let {
                MenuTextItem(
                    label = stringResource(
                        id = R.string.connection_security_panel_issued_to,
                        CertificateUtils.subjectOrganization(it) ?: "",
                    ),
                    description = stringResource(id = R.string.connection_security_panel_qualified_certificate),
                    onClick = onViewQWACClick,
                )
            }
        } else {
            MenuItem(
                label = stringResource(id = R.string.connection_security_panel_not_secure),
                beforeIconPainter = painterResource(id = iconsR.drawable.mozac_ic_lock_slash_24),
                state = MenuItemState.WARNING,
            )
        }

        if (!isLocalPdf && securityIssues.isNotEmpty()) {
            securityIssues.forEach { issue ->
                MenuItem(
                    label = issue,
                    beforeIconPainter = painterResource(
                        id = if (isSecurityBlocked) {
                            iconsR.drawable.mozac_ic_shield_cross_24
                        } else {
                            iconsR.drawable.mozac_ic_shield_exclamation_mark_24
                        },
                    ),
                    state = MenuItemState.WARNING,
                )
            }
        }
    }
}

@Immutable
private data class ProtectionPanelBannerContent(
    val title: String,
    val description: String?,
    val imageId: Int? = null,
    val iconId: Int? = null,
    val badgeTint: Color = Color.Unspecified,
    val isGradient: Boolean = false,
)

@Composable
private fun protectionPanelBannerContent(
    isSecured: Boolean,
    isTrackingProtectionEnabled: Boolean,
    numberOfTrackersBlocked: Int,
    isSecurityBlocked: Boolean,
    hasHeavyTrackingWarning: Boolean,
): ProtectionPanelBannerContent {
    val appName = stringResource(id = R.string.app_name_firefox)
    val protectedTitle = stringResource(id = R.string.protection_panel_banner_protected_title, appName)
    val warningTint = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) {
        Color(0xFFFFA726)
    } else {
        Color(0xFFD96B00)
    }
    return when {
        isSecurityBlocked -> ProtectionPanelBannerContent(
            iconId = iconsR.drawable.mozac_ic_shield_cross_24,
            badgeTint = MaterialTheme.colorScheme.error,
            title = stringResource(id = R.string.security_blocked_dialog_title),
            description = stringResource(id = R.string.protection_panel_banner_not_secure_description),
        )
        !isSecured -> ProtectionPanelBannerContent(
            iconId = iconsR.drawable.mozac_ic_lock_slash_24,
            badgeTint = MaterialTheme.colorScheme.error,
            title = stringResource(id = R.string.protection_panel_banner_not_secure_title),
            description = stringResource(id = R.string.protection_panel_banner_not_secure_description),
        )
        !isTrackingProtectionEnabled -> ProtectionPanelBannerContent(
            iconId = iconsR.drawable.mozac_ic_shield_slash_24,
            badgeTint = MaterialTheme.colorScheme.error,
            title = stringResource(id = R.string.protection_panel_banner_not_protected_title),
            description = stringResource(
                id = R.string.protection_panel_banner_not_protected_description,
                appName,
            ),
        )
        hasHeavyTrackingWarning -> ProtectionPanelBannerContent(
            iconId = iconsR.drawable.mozac_ic_shield_exclamation_mark_24,
            badgeTint = warningTint,
            title = stringResource(id = R.string.protection_panel_banner_heavy_tracking_title),
            description = if (numberOfTrackersBlocked > 0) {
                pluralStringResource(
                    id = R.plurals.protection_panel_banner_heavy_tracking_description,
                    count = numberOfTrackersBlocked,
                    appName,
                    numberOfTrackersBlocked,
                )
            } else {
                stringResource(
                    id = R.string.protection_panel_banner_heavy_tracking_description_fallback,
                    appName,
                )
            },
        )
        else -> ProtectionPanelBannerContent(
            imageId = R.drawable.kit_head_protection_blocker_banner,
            title = protectedTitle,
            description = if (numberOfTrackersBlocked > 0) {
                pluralStringResource(
                    id = R.plurals.protection_panel_banner_protected_blocked_trackers_description,
                    count = numberOfTrackersBlocked,
                    numberOfTrackersBlocked,
                )
            } else {
                stringResource(id = R.string.protection_panel_banner_protected_no_blocked_trackers_description)
            },
            isGradient = true,
        )
    }
}

@Composable
private fun ProtectionPanelBanner(
    isSecured: Boolean,
    isTrackingProtectionEnabled: Boolean,
    numberOfTrackersBlocked: Int,
    isSecurityBlocked: Boolean = false,
    hasHeavyTrackingWarning: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val content = protectionPanelBannerContent(
        isSecured = isSecured,
        isTrackingProtectionEnabled = isTrackingProtectionEnabled,
        numberOfTrackersBlocked = numberOfTrackersBlocked,
        isSecurityBlocked = isSecurityBlocked,
        hasHeavyTrackingWarning = hasHeavyTrackingWarning,
    )
    val mergedContentDescription = if (content.description == null) {
        content.title
    } else {
        "${content.title}. ${content.description}"
    }
    val borderStroke = BorderStroke(
        width = 0.5.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(PANEL_CARD_SHAPE)
            .background(color = MaterialTheme.colorScheme.surfaceBright)
            .then(
                if (content.isGradient) {
                    Modifier.background(brush = FirefoxTheme.gradients.accentSubtle.brush)
                } else {
                    Modifier
                },
            )
            .border(border = borderStroke, shape = PANEL_CARD_SHAPE)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .clearAndSetSemantics {
                contentDescription = mergedContentDescription
                if (onClick != null) {
                    role = Role.Button
                    onClick { onClick(); true }
                }
            },
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = FirefoxTheme.layout.space.static200,
                vertical = FirefoxTheme.layout.space.static150,
            ),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (content.iconId != null) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .background(
                            color = content.badgeTint.copy(alpha = 0.14f),
                            shape = BANNER_BADGE_SHAPE,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(id = content.iconId),
                        contentDescription = null,
                        tint = content.badgeTint,
                        modifier = Modifier.size(22.dp),
                    )
                }
            } else if (content.imageId != null) {
                Image(
                    modifier = Modifier.size(BANNER_IMAGE_SIZE),
                    painter = painterResource(id = content.imageId),
                    contentDescription = null,
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
                    BannerTexts(title = content.title, description = content.description)
                }
            }

            if (onClick != null) {
                Icon(
                    painter = painterResource(id = iconsR.drawable.mozac_ic_chevron_right_24),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun BannerTexts(title: String, description: String?) {
    Text(text = title, style = FirefoxTheme.typography.headline7)
    if (description != null) {
        Text(
            text = description,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = FirefoxTheme.typography.body2,
        )
    }
}

@Composable
@Suppress("CognitiveComplexMethod")
private fun WebsitePermissionsMenuGroup(
    websitePermissions: List<WebsitePermission>,
    onAutoplayValueClick: (AutoplayValue) -> Unit,
    onToggleablePermissionClick: (WebsitePermission.Toggleable) -> Unit,
) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Text(
                text = stringResource(id = R.string.protection_panel_permissions_title),
                color = MaterialTheme.colorScheme.primary,
                style = FirefoxTheme.typography.subtitle2.copy(fontWeight = FontWeight.SemiBold),
                modifier = Modifier.semantics { heading() },
            )
        }

        MenuGroup {
            websitePermissions.forEach { websitePermission ->
                val stateDescription: String = when (websitePermission) {
                    is WebsitePermission.Autoplay -> {
                        AutoplayValue.entries.find { it == websitePermission.autoplayValue }?.title?.let {
                            stringResource(
                                it,
                            )
                        } ?: ""
                    }

                    is WebsitePermission.Toggleable -> {
                        if (websitePermission.isBlockedByAndroid) {
                            stringResource(id = R.string.phone_feature_blocked_by_android)
                        } else if (websitePermission.isEnabled) {
                            stringResource(id = R.string.preference_option_phone_feature_allowed)
                        } else {
                            stringResource(id = R.string.preference_option_phone_feature_blocked)
                        }
                    }
                }

                MenuItem(
                    label = stringResource(id = websitePermission.deviceFeature.getLabelId()),
                    beforeIconPainter = painterResource(id = websitePermission.deviceFeature.getIconId()),
                    stateDescription = stateDescription,
                    afterContent = when (websitePermission) {
                        is WebsitePermission.Autoplay -> {
                            { AutoplayDropdownMenu(websitePermission, onAutoplayValueClick) }
                        }

                        is WebsitePermission.Toggleable -> {
                            {
                                WebsitePermissionToggle(
                                    websitePermission,
                                    stateDescription,
                                    onToggleablePermissionClick,
                                )
                            }
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun WebsitePermissionToggle(
    websitePermission: WebsitePermission.Toggleable,
    toggleLabel: String,
    onToggleablePermissionClick: (WebsitePermission.Toggleable) -> Unit,
) {
    Column(
        modifier = Modifier
            .clip(PANEL_BADGE_SHAPE)
            .clickable { onToggleablePermissionClick(websitePermission) }
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .semantics { role = Role.Switch },
    ) {
        Text(
            text = toggleLabel,
            modifier = Modifier.fillMaxWidth(DROPDOWN_TEXT_WIDTH_FRACTION),
            color = MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.End,
            maxLines = 2,
            style = FirefoxTheme.typography.body1,
        )
    }
}

@Composable
private fun AutoplayDropdownMenu(
    websitePermission: WebsitePermission.Autoplay,
    onAutoplayValueClick: (AutoplayValue) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }

    val dropdownItems = AutoplayValue.entries.map { autoplayValueEntry ->
        CheckableItem(
            text = Text.String(stringResource(id = autoplayValueEntry.title)),
            isChecked = autoplayValueEntry == websitePermission.autoplayValue,
            onClick = {
                expanded = false
                onAutoplayValueClick(autoplayValueEntry)
            },
        )
    }

    Column(
        modifier = Modifier
            .clip(PANEL_BADGE_SHAPE)
            .clickable { expanded = true }
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .semantics { role = Role.DropdownList },
    ) {
        val placeholderText = dropdownItems.find { it.isChecked }?.text?.value ?: ""

        Row(
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = placeholderText,
                modifier = Modifier.fillMaxWidth(DROPDOWN_TEXT_WIDTH_FRACTION),
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.End,
                maxLines = 2,
                style = FirefoxTheme.typography.body1,
            )

            Spacer(modifier = Modifier.width(4.dp))

            Box {
                Icon(
                    painter = painterResource(id = iconsR.drawable.mozac_ic_dropdown_arrow),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )

                if (expanded) {
                    DropdownMenu(
                        expanded = true,
                        menuItems = dropdownItems,
                        onDismissRequest = { expanded = false },
                    )
                }
            }
        }
    }
}

@Composable
private fun GhostVisionLockdownBanner(
    canExit: Boolean,
    onExitClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(PANEL_CARD_SHAPE)
            .background(color = MaterialTheme.colorScheme.surfaceBright)
            .border(
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                shape = PANEL_CARD_SHAPE,
            )
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                painter = painterResource(id = iconsR.drawable.mozac_ic_shield_exclamation_mark_24),
                contentDescription = null,
                modifier = Modifier.size(22.dp),
                tint = MaterialTheme.colorScheme.error,
            )
            Text(
                text = stringResource(id = R.string.adaptive_tracker_lockdown_banner_title),
                modifier = Modifier.weight(1f),
                color = MaterialTheme.colorScheme.error,
                style = FirefoxTheme.typography.headline7.copy(fontWeight = FontWeight.SemiBold),
            )
        }
        Text(
            text = stringResource(id = R.string.adaptive_tracker_lockdown_banner_body),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = FirefoxTheme.typography.caption,
        )
        if (canExit) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                Text(
                    text = stringResource(id = R.string.adaptive_tracker_lockdown_exit),
                    modifier = Modifier
                        .clip(PANEL_BADGE_SHAPE)
                        .clickable(onClick = onExitClick)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    color = MaterialTheme.colorScheme.error,
                    style = FirefoxTheme.typography.button,
                )
            }
        }
    }
}

@PreviewLightDark
@Composable
private fun ProtectionPanelPreview() {
    FirefoxTheme {
        Column(
            modifier = Modifier
                .background(color = MaterialTheme.colorScheme.surface),
        ) {
            ProtectionPanel(
                websiteInfoState = WebsiteInfoState(
                    isSecured = true,
                    websiteUrl = "https://www.mozilla.org",
                    websiteTitle = "Mozilla",
                    certificate = null,
                ),
                icon = null,
                isTrackingProtectionEnabled = true,
                isGlobalTrackingProtectionEnabled = true,
                isLocalPdf = false,
                numberOfTrackersBlocked = 5,
                websitePermissions = listOf(
                    WebsitePermission.Autoplay(
                        AutoplayValue.AUTOPLAY_BLOCK_AUDIBLE,
                        true,
                        PhoneFeature.AUTOPLAY,
                    ),
                ),
                onTrackerBlockedMenuClick = {},
                onTrackingProtectionToggleClick = {},
                onClearSiteDataMenuClick = {},
                onPrivacySecuritySettingsClick = {},
                onAutoplayValueClick = {},
                onToggleablePermissionClick = {},
                onViewCertificateClick = {},
                onViewQWACClick = {},
            )
        }
    }
}
