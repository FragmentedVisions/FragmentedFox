/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.trackingprotection.adaptive

import mozilla.components.concept.engine.EngineSession.TrackingProtectionPolicy.TrackingCategory
import mozilla.components.feature.protection.dashboard.TrackerCategory

/**
 * Enforcement action applied by GhostVision to a domain.
 */
enum class TrackerAction {
    ALLOW,
    COOKIE_BLOCK,
    BLOCK,
    ;

    companion object {
        fun fromName(raw: String?): TrackerAction? =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
    }
}

/**
 * Tracker category tracked by GhostVision.
 */
enum class AdaptiveTrackerCategory {
    TRACKING_CONTENT,
    CROSS_SITE_TRACKING_COOKIES,
    SOCIAL_MEDIA_TRACKERS,
    FINGERPRINTERS,
    CRYPTOMINERS,
    ;

    fun toTrackingCategory(): TrackingCategory = when (this) {
        TRACKING_CONTENT -> TrackingCategory.SCRIPTS_AND_SUB_RESOURCES
        CROSS_SITE_TRACKING_COOKIES -> TrackingCategory.AD
        SOCIAL_MEDIA_TRACKERS -> TrackingCategory.MOZILLA_SOCIAL
        FINGERPRINTERS -> TrackingCategory.FINGERPRINTING
        CRYPTOMINERS -> TrackingCategory.CRYPTOMINING
    }

    fun toDashboardCategory(): TrackerCategory = when (this) {
        TRACKING_CONTENT -> TrackerCategory.TRACKING_CONTENT
        CROSS_SITE_TRACKING_COOKIES -> TrackerCategory.CROSS_SITE_COOKIES
        SOCIAL_MEDIA_TRACKERS -> TrackerCategory.SOCIAL_MEDIA_TRACKERS
        FINGERPRINTERS -> TrackerCategory.FINGERPRINTERS
        CRYPTOMINERS -> TrackerCategory.CRYPTOMINERS
    }

    companion object {
        fun fromName(raw: String?): AdaptiveTrackerCategory =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: TRACKING_CONTENT
    }
}

/**
 * Persisted rule learned on-device or overridden by the user.
 */
data class LearnedTrackerEntry(
    val domain: String,
    val category: AdaptiveTrackerCategory,
    val action: TrackerAction,
    val distinctSites: Int,
    val learnedAtMs: Long,
    val isUserOverride: Boolean = false,
)

/**
 * Runtime record of a request blocked or cookie-stripped on a page.
 */
data class BlockedTrackerRecord(
    val url: String,
    val domain: String,
    val category: AdaptiveTrackerCategory,
    val action: TrackerAction,
    val source: String,
    val cookiesBlocked: Boolean,
)

/**
 * Deduplicated GhostVision domain entry displayed for per-domain controls in the Trust Panel.
 */
data class GhostVisionPageDomain(
    val domain: String,
    val category: AdaptiveTrackerCategory,
    val action: TrackerAction,
    val source: String,
    val isUserOverride: Boolean,
    val isSiteScopedOverride: Boolean = false,
)

/**
 * Category of event shown in the live GhostVision activity feed.
 */
enum class GhostActivityType {
    BLOCKED,
    COOKIE_STRIPPED,
    SURROGATE,
    CNAME_UNCLOAKED,
    REDIRECT_UNWRAPPED,
    LINK_CLEANED,
    LOCKDOWN_BLOCKED,
}

/**
 * Ephemeral in-memory entry for the live GhostVision activity feed (never recorded for private tabs).
 */
data class GhostActivityEntry(
    val id: Long,
    val timestampMs: Long,
    val pageHost: String,
    val targetDomain: String,
    val action: TrackerAction,
    val source: String,
    val category: AdaptiveTrackerCategory,
    val type: GhostActivityType,
)

/**
 * Summary counts returned after importing a GhostVision rules backup.
 */
data class AdaptiveImportResult(
    val learnedCount: Int,
    val overridesCount: Int,
    val exceptionsCount: Int,
)

/**
 * Aggregate blocked counts per category for a single UTC day.
 */
data class DailyCategoryStats(
    val dayEpoch: Long,
    val counts: Map<AdaptiveTrackerCategory, Int>,
)

/**
 * Immutable snapshot of GhostVision settings, rules, and counts.
 */
data class AdaptiveBlockerState(
    val enabled: Boolean = true,
    val learningEnabled: Boolean = true,
    val strictMode: Boolean = false,
    val stripLinkTrackers: Boolean = true,
    val autoLockdownOnRedShield: Boolean = true,
    val cnameUncloaking: Boolean = true,
    val useSurrogates: Boolean = true,
    val stripFirstPartyTrackingCookies: Boolean = true,
    val blockThirdPartyBeacons: Boolean = true,
    val stripCrossSiteReferrers: Boolean = false,
    val webrtcStrictProtection: Boolean = true,
    val lockdownModeActive: Boolean = false,
    val privateLockdownActive: Boolean = false,
    val lockdownTriggerHost: String? = null,
    val quarantinedHosts: Set<String> = emptySet(),
    val seedTrackerCount: Int = 0,
    val cookieOnlyProtectedCount: Int = 0,
    val learnedTrackers: List<LearnedTrackerEntry> = emptyList(),
    val userOverrides: Map<String, TrackerAction> = emptyMap(),
    val siteOverrides: Map<String, Map<String, TrackerAction>> = emptyMap(),
    val siteExceptions: Set<String> = emptySet(),
    val compatibilitySites: Set<String> = emptySet(),
    val sightingDomainCount: Int = 0,
    val totalBlockedCount: Long = 0L,
    val seedBlockedCount: Long = 0L,
    val learnedBlockedCount: Long = 0L,
    val linksCleanedCount: Long = 0L,
    val lockdownBlockedCount: Long = 0L,
    val weeklyBlockedCount: Int = 0,
)
