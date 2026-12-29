/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.components.toolbar

import androidx.core.net.toUri
import mozilla.components.browser.state.state.SecurityInfo
import mozilla.components.browser.state.state.SessionState
import mozilla.components.compose.browser.toolbar.concept.Action.ActionButton.IconTint
import mozilla.components.concept.engine.EngineSession.TrackingProtectionPolicy.TrackingCategory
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

private const val AGGRESSIVE_TRACKER_COUNT_THRESHOLD = 8
private const val AGGRESSIVE_TRACKER_HOST_THRESHOLD = 5

internal enum class SiteSecurityLayerFailure {
    NO_HTTPS,
    MIXED_CONTENT,
    WEAK_OR_INVALID_CERT,
    AGGRESSIVE_TRACKING,
}

internal data class SiteSecurityIndicator(
    val drawableResId: Int,
    val iconTint: IconTint,
    val isClickable: Boolean,
)

internal data class SiteSecurityInspection(
    val indicator: SiteSecurityIndicator,
    val failedLayers: Set<SiteSecurityLayerFailure>,
    val shouldHardBlock: Boolean,
)

private fun hasAggressiveTrackingBlocks(session: SessionState): Boolean {
    val blocked = session.trackingProtection.blockedTrackers
    if (blocked.size >= AGGRESSIVE_TRACKER_COUNT_THRESHOLD) {
        return true
    }

    val hasHighRiskCategory = blocked.any { tracker ->
        tracker.trackingCategories.any { category ->
            category == TrackingCategory.CRYPTOMINING || category == TrackingCategory.FINGERPRINTING
        }
    }
    if (hasHighRiskCategory) {
        return true
    }

    val distinctHostCount = blocked.map { tracker ->
        runCatching { tracker.url.toUri().host }.getOrNull()?.takeIf { it.isNotBlank() } ?: tracker.url
    }.distinct().size
    return distinctHostCount >= AGGRESSIVE_TRACKER_HOST_THRESHOLD
}

private fun hasWeakCertificate(securityInfo: SecurityInfo): Boolean {
    val sigAlg = securityInfo.certificate?.sigAlgName.orEmpty()
    return securityInfo.isException ||
        sigAlg.contains("SHA1", ignoreCase = true) ||
        sigAlg.contains("MD5", ignoreCase = true)
}

internal fun inspectSiteSecurity(
    session: SessionState?,
    isSecurityBlocked: Boolean,
): SiteSecurityInspection {
    val url = session?.content?.url.orEmpty()
    val securityInfo = session?.content?.securityInfo

    if (url.isContentUrl()) {
        return SiteSecurityInspection(
            indicator = SiteSecurityIndicator(
                drawableResId = iconsR.drawable.mozac_ic_page_portrait_24,
                iconTint = IconTint.DEFAULT,
                isClickable = true,
            ),
            failedLayers = emptySet(),
            shouldHardBlock = false,
        )
    }

    if (isSecurityBlocked || securityInfo?.isBlocked == true) {
        return SiteSecurityInspection(
            indicator = SiteSecurityIndicator(
                drawableResId = iconsR.drawable.mozac_ic_shield_cross_24,
                iconTint = IconTint.INSECURE,
                isClickable = true,
            ),
            failedLayers = emptySet(),
            shouldHardBlock = false,
        )
    }

    val isInternalScheme = INTERNAL_SCHEMES.any { url.startsWith(it, ignoreCase = true) }
    if (session == null || securityInfo == null || securityInfo == SecurityInfo.Unknown || isInternalScheme) {
        return SiteSecurityInspection(
            indicator = SiteSecurityIndicator(
                drawableResId = iconsR.drawable.mozac_ic_globe_24,
                iconTint = IconTint.DEFAULT,
                isClickable = false,
            ),
            failedLayers = emptySet(),
            shouldHardBlock = false,
        )
    }

    val isHttp = url.startsWith("http://", ignoreCase = true)
    val isHttps = url.startsWith("https://", ignoreCase = true)
    val failedLayers = mutableSetOf<SiteSecurityLayerFailure>()

    if (isHttp || isHttps) {
        if (isHttp) {
            failedLayers.add(SiteSecurityLayerFailure.NO_HTTPS)
        }
        if (securityInfo.hasMixedContent) {
            failedLayers.add(SiteSecurityLayerFailure.MIXED_CONTENT)
        }
        if (hasWeakCertificate(securityInfo) || (isHttps && securityInfo.isSecure && securityInfo.certificate == null)) {
            failedLayers.add(SiteSecurityLayerFailure.WEAK_OR_INVALID_CERT)
        }
        if (hasAggressiveTrackingBlocks(session)) {
            failedLayers.add(SiteSecurityLayerFailure.AGGRESSIVE_TRACKING)
        }
    }

    if (failedLayers.size >= 2) {
        return SiteSecurityInspection(
            indicator = SiteSecurityIndicator(
                drawableResId = iconsR.drawable.mozac_ic_shield_cross_24,
                iconTint = IconTint.INSECURE,
                isClickable = true,
            ),
            failedLayers = failedLayers,
            shouldHardBlock = true,
        )
    }

    val hasTrackingProtectionWarning = securityInfo.isSecure &&
        (!session.trackingProtection.enabled || session.trackingProtection.ignoredOnTrackingProtection)
    if (failedLayers.size == 1 || hasTrackingProtectionWarning) {
        return SiteSecurityInspection(
            indicator = SiteSecurityIndicator(
                drawableResId = iconsR.drawable.mozac_ic_shield_exclamation_mark_24,
                iconTint = IconTint.WARNING,
                isClickable = true,
            ),
            failedLayers = failedLayers,
            shouldHardBlock = false,
        )
    }

    if (securityInfo.isSecure) {
        return SiteSecurityInspection(
            indicator = SiteSecurityIndicator(
                drawableResId = iconsR.drawable.mozac_ic_shield_checkmark_24,
                iconTint = IconTint.SECURE,
                isClickable = true,
            ),
            failedLayers = emptySet(),
            shouldHardBlock = false,
        )
    }

    return SiteSecurityInspection(
        indicator = SiteSecurityIndicator(
            drawableResId = iconsR.drawable.mozac_ic_globe_24,
            iconTint = IconTint.DEFAULT,
            isClickable = false,
        ),
        failedLayers = emptySet(),
        shouldHardBlock = false,
    )
}

internal fun resolveSiteSecurityIndicator(
    session: SessionState?,
    isSecurityBlocked: Boolean,
): SiteSecurityIndicator = inspectSiteSecurity(session, isSecurityBlocked).indicator
