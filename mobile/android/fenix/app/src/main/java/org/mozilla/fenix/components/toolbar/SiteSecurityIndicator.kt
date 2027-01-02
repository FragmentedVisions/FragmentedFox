/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.components.toolbar

import androidx.annotation.StringRes
import androidx.core.net.toUri
import mozilla.components.browser.errorpages.ErrorType
import mozilla.components.browser.state.state.SecurityInfo
import mozilla.components.browser.state.state.SessionState
import mozilla.components.compose.browser.toolbar.concept.Action.ActionButton.IconTint
import mozilla.components.concept.engine.EngineSession.TrackingProtectionPolicy.TrackingCategory
import mozilla.components.concept.engine.content.blocking.TrackerLog
import mozilla.components.support.ktx.kotlin.isContentUrl
import org.mozilla.fenix.R
import java.security.interfaces.ECPublicKey
import java.security.interfaces.RSAPublicKey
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
private const val MIN_RSA_KEY_BITS = 2048
private const val MIN_EC_KEY_BITS = 224

internal enum class SiteSecurityLayerFailure(@param:StringRes val reasonResId: Int) {
    NO_HTTPS(R.string.security_check_no_https),
    MIXED_CONTENT(R.string.security_check_mixed_content),
    ACTIVE_MIXED_CONTENT(R.string.security_check_active_mixed_content),
    WEAK_OR_INVALID_CERT(R.string.security_check_weak_or_invalid_cert),
    AGGRESSIVE_TRACKING(R.string.security_check_aggressive_tracking),
    URL_SPOOFING(R.string.security_check_url_spoofing),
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

@StringRes
internal fun errorTypeSecurityReasonResId(errorType: ErrorType): Int = when (errorType) {
    ErrorType.ERROR_SECURITY_BAD_CERT -> R.string.security_check_bad_cert
    ErrorType.ERROR_SECURITY_SSL -> R.string.security_check_outdated_tls
    ErrorType.ERROR_BAD_HSTS_CERT -> R.string.security_check_hsts_cert
    ErrorType.ERROR_SAFEBROWSING_HARMFUL_URI,
    ErrorType.ERROR_SAFEBROWSING_MALWARE_URI,
    ErrorType.ERROR_SAFEBROWSING_PHISHING_URI,
    ErrorType.ERROR_SAFEBROWSING_UNWANTED_URI,
    ErrorType.ERROR_HARMFULADDON_URI,
    -> R.string.security_check_known_threat
    else -> R.string.security_check_multiple_failures
}

internal fun isLocalNetworkHost(host: String): Boolean {
    val raw = host.trim().lowercase().removePrefix("[").removeSuffix("]").trimEnd('.')
    val ipv4MappedPrefix = ":" + ":ffff:"
    val h = if (raw.startsWith(ipv4MappedPrefix)) raw.removePrefix(ipv4MappedPrefix) else raw
    if (h.isEmpty()) {
        return false
    }
    if (h == "localhost" || h.endsWith(".localhost") || h.endsWith(".local")) {
        return true
    }
    if (h == (":" + ":1") || h.startsWith("fe80:")) {
        return true
    }
    if (h.contains(':') && (h.startsWith("fc") || h.startsWith("fd")) && h.substringBefore(':').length == 4) {
        return true
    }
    val parts = h.split('.')
    if (parts.size != 4) {
        return false
    }
    val octets = parts.map { it.toIntOrNull() ?: return false }
    if (octets.any { it !in 0..255 }) {
        return false
    }
    return octets[0] == 0 ||
        octets[0] == 127 ||
        octets[0] == 10 ||
        (octets[0] == 192 && octets[1] == 168) ||
        (octets[0] == 169 && octets[1] == 254) ||
        (octets[0] == 172 && octets[1] in 16..31)
}

internal fun isLocalNetworkUrl(url: String?): Boolean {
    if (url.isNullOrBlank()) {
        return false
    }
    val host = runCatching { url.toUri().host }.getOrNull() ?: return false
    return isLocalNetworkHost(host)
}

private fun hasAggressiveTrackingBlocks(
    session: SessionState,
    extraBlockedTrackers: List<TrackerLog> = emptyList(),
): Boolean {
    val blocked = session.trackingProtection.blockedTrackers
    val totalCount = blocked.size + extraBlockedTrackers.size
    if (totalCount >= AGGRESSIVE_TRACKER_COUNT_THRESHOLD) {
        return true
    }

    val hasHighRiskCategory = blocked.any { tracker ->
        tracker.trackingCategories.any { category ->
            category == TrackingCategory.CRYPTOMINING || category == TrackingCategory.FINGERPRINTING
        }
    } || extraBlockedTrackers.any { tracker ->
        tracker.blockedCategories.any { category ->
            category == TrackingCategory.CRYPTOMINING || category == TrackingCategory.FINGERPRINTING
        }
    }
    if (hasHighRiskCategory) {
        return true
    }

    val allUrls = blocked.map { it.url } + extraBlockedTrackers.map { it.url }
    val distinctHostCount = allUrls.map { url ->
        runCatching { url.toUri().host }.getOrNull()?.takeIf { it.isNotBlank() } ?: url
    }.distinct().size
    return distinctHostCount >= AGGRESSIVE_TRACKER_HOST_THRESHOLD
}

private fun hasWeakCertificate(securityInfo: SecurityInfo): Boolean {
    if (securityInfo.isException) {
        return true
    }
    val cert = securityInfo.certificate ?: return false
    val sigAlg = cert.sigAlgName.orEmpty()
    if (sigAlg.contains("SHA1", ignoreCase = true) || sigAlg.contains("MD5", ignoreCase = true)) {
        return true
    }
    if (runCatching { cert.checkValidity() }.isFailure) {
        return true
    }
    val key = cert.publicKey
    return (key is RSAPublicKey && key.modulus.bitLength() < MIN_RSA_KEY_BITS) ||
        (key is ECPublicKey && key.params.order.bitLength() < MIN_EC_KEY_BITS)
}

private fun hasSuspiciousUrlSpoofing(url: String): Boolean {
    val parsed = runCatching { url.toUri() }.getOrNull() ?: return false
    return !parsed.userInfo.isNullOrEmpty()
}

internal fun inspectSiteSecurity(
    session: SessionState?,
    isSecurityBlocked: Boolean,
    isHttpsOnlyWarning: Boolean = false,
    extraBlockedTrackers: List<TrackerLog> = emptyList(),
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

    if (isHttpsOnlyWarning) {
        return SiteSecurityInspection(
            indicator = SiteSecurityIndicator(
                drawableResId = iconsR.drawable.mozac_ic_shield_exclamation_mark_24,
                iconTint = IconTint.WARNING,
                isClickable = true,
            ),
            failedLayers = setOf(SiteSecurityLayerFailure.NO_HTTPS),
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

    val urlHost = runCatching { url.toUri().host }.getOrNull()?.lowercase()?.trimEnd('.').orEmpty()
    val infoHost = securityInfo.host.lowercase().trimEnd('.')
    val matchesHost = infoHost.isEmpty() || urlHost.isEmpty() || infoHost == urlHost

    val isHttp = url.startsWith("http://", ignoreCase = true)
    val isHttps = url.startsWith("https://", ignoreCase = true)
    val isLocalNetwork = isLocalNetworkUrl(url)
    val failedLayers = mutableSetOf<SiteSecurityLayerFailure>()

    if (isHttp || isHttps) {
        if (isHttp) {
            failedLayers.add(SiteSecurityLayerFailure.NO_HTTPS)
        }
        if (matchesHost) {
            if (securityInfo.hasActiveMixedContent) {
                failedLayers.add(SiteSecurityLayerFailure.ACTIVE_MIXED_CONTENT)
            } else if (securityInfo.hasMixedContent) {
                failedLayers.add(SiteSecurityLayerFailure.MIXED_CONTENT)
            }
            if (hasWeakCertificate(securityInfo)) {
                failedLayers.add(SiteSecurityLayerFailure.WEAK_OR_INVALID_CERT)
            }
        }
        if (hasAggressiveTrackingBlocks(session, extraBlockedTrackers)) {
            failedLayers.add(SiteSecurityLayerFailure.AGGRESSIVE_TRACKING)
        }
        if (!isLocalNetwork && hasSuspiciousUrlSpoofing(url)) {
            failedLayers.add(SiteSecurityLayerFailure.URL_SPOOFING)
        }
    }

    val hardBlockLayers = failedLayers.filterNot { it == SiteSecurityLayerFailure.AGGRESSIVE_TRACKING }
    val shouldHardBlock = !isLocalNetwork &&
        (hardBlockLayers.size >= 2 || (SiteSecurityLayerFailure.AGGRESSIVE_TRACKING in failedLayers && hardBlockLayers.any { it != SiteSecurityLayerFailure.NO_HTTPS }))
    if (shouldHardBlock) {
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
    if (failedLayers.isNotEmpty() || hasTrackingProtectionWarning) {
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
    isHttpsOnlyWarning: Boolean = false,
    extraBlockedTrackers: List<TrackerLog> = emptyList(),
): SiteSecurityIndicator = inspectSiteSecurity(
    session = session,
    isSecurityBlocked = isSecurityBlocked,
    isHttpsOnlyWarning = isHttpsOnlyWarning,
    extraBlockedTrackers = extraBlockedTrackers,
).indicator
