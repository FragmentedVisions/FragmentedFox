/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.components.toolbar

import mozilla.components.browser.state.state.SecurityInfo
import mozilla.components.browser.state.state.SessionState
import mozilla.components.compose.browser.toolbar.concept.Action.ActionButton.IconTint
import mozilla.components.support.ktx.kotlin.isContentUrl
import mozilla.components.ui.icons.R as iconsR

private val INTERNAL_SCHEMES = listOf(
    "about:",
    "moz-extension:",
    "resource:",
    "chrome:",
    "file:",
    "blob:",
    "data:",
    "javascript:",
)

internal data class SiteSecurityIndicator(
    val drawableResId: Int,
    val iconTint: IconTint,
    val isClickable: Boolean,
)

internal fun resolveSiteSecurityIndicator(
    session: SessionState?,
    isSecurityBlocked: Boolean,
): SiteSecurityIndicator {
    val url = session?.content?.url.orEmpty()
    val securityInfo = session?.content?.securityInfo

    if (url.isContentUrl()) {
        return SiteSecurityIndicator(
            drawableResId = iconsR.drawable.mozac_ic_page_portrait_24,
            iconTint = IconTint.DEFAULT,
            isClickable = true,
        )
    }

    if (!isSecurityBlocked && (securityInfo == null || securityInfo == SecurityInfo.Unknown)) {
        return SiteSecurityIndicator(
            drawableResId = iconsR.drawable.mozac_ic_globe_24,
            iconTint = IconTint.DEFAULT,
            isClickable = false,
        )
    }

    val isInternalScheme = INTERNAL_SCHEMES.any { url.startsWith(it, ignoreCase = true) }
    if (isInternalScheme && !isSecurityBlocked && securityInfo?.isBlocked != true) {
        return SiteSecurityIndicator(
            drawableResId = iconsR.drawable.mozac_ic_globe_24,
            iconTint = IconTint.DEFAULT,
            isClickable = false,
        )
    }

    if (
        isSecurityBlocked ||
        securityInfo?.isBlocked == true ||
        securityInfo?.isException == true ||
        url.startsWith("http://", ignoreCase = true)
    ) {
        return SiteSecurityIndicator(
            drawableResId = iconsR.drawable.mozac_ic_shield_cross_24,
            iconTint = IconTint.INSECURE,
            isClickable = true,
        )
    }

    if (
        securityInfo is SecurityInfo.Insecure &&
        url.startsWith("https://", ignoreCase = true) &&
        securityInfo.hasMixedContent
    ) {
        return SiteSecurityIndicator(
            drawableResId = iconsR.drawable.mozac_ic_shield_exclamation_mark_24,
            iconTint = IconTint.WARNING,
            isClickable = true,
        )
    }

    if (
        securityInfo?.isSecure == true &&
        (
            securityInfo.hasMixedContent ||
                session?.trackingProtection?.ignoredOnTrackingProtection == true ||
                session?.trackingProtection?.enabled == false
            )
    ) {
        return SiteSecurityIndicator(
            drawableResId = iconsR.drawable.mozac_ic_shield_exclamation_mark_24,
            iconTint = IconTint.WARNING,
            isClickable = true,
        )
    }

    if (securityInfo?.isSecure == true) {
        return SiteSecurityIndicator(
            drawableResId = iconsR.drawable.mozac_ic_shield_checkmark_24,
            iconTint = IconTint.SECURE,
            isClickable = true,
        )
    }

    return SiteSecurityIndicator(
        drawableResId = iconsR.drawable.mozac_ic_globe_24,
        iconTint = IconTint.DEFAULT,
        isClickable = false,
    )
}
