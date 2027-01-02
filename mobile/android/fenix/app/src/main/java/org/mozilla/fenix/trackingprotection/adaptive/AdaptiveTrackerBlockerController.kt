/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.trackingprotection.adaptive

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.core.net.toUri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import mozilla.components.concept.engine.content.blocking.TrackerLog
import mozilla.components.concept.engine.webextension.MessageHandler
import mozilla.components.concept.engine.webextension.Port
import mozilla.components.concept.engine.webextension.WebExtensionRuntime
import mozilla.components.feature.protection.dashboard.TrackersBlockedCategory
import mozilla.components.support.base.log.logger.Logger
import mozilla.components.support.webextensions.BuiltInWebExtensionController
import org.json.JSONObject
import org.mozilla.fenix.R
import java.util.Locale
import mozilla.components.ui.icons.R as iconsR

/**
 * Coordinates the built-in GhostVision WebExtension, persistent storage,
 * Red Shield quarantine and Lockdown Mode state, isolated private-mode runtime logs,
 * and observable state flows for Fenix UI.
 */
class AdaptiveTrackerBlockerController(
    private val context: Context,
    private val storage: AdaptiveTrackerBlockerStorage = AdaptiveTrackerBlockerStorage(context),
) {
    private val logger = Logger("GhostVision")
    private val mainHandler = Handler(Looper.getMainLooper())
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val extensionController = BuiltInWebExtensionController(
        extensionId = EXTENSION_ID,
        extensionUrl = EXTENSION_URL,
        defaultPort = PORT_NAME,
    )

    private val recordsLock = Any()
    private val normalBlockedByHost = LinkedHashMap<String, LinkedHashMap<String, BlockedTrackerRecord>>()
    private val privateBlockedByHost = LinkedHashMap<String, LinkedHashMap<String, BlockedTrackerRecord>>()
    private val activityLogDeque = ArrayDeque<GhostActivityEntry>()
    private var nextActivityId: Long = 1L

    private val lockdownLock = Any()
    private var manualLockdownActive: Boolean = false
    private var autoNormalLockdownActive: Boolean = false
    private var autoNormalLockdownSessionId: String? = null
    private var autoPrivateLockdownActive: Boolean = false
    private var autoPrivateLockdownSessionId: String? = null
    private var normalLockdownTriggerHost: String? = null
    private val normalQuarantinedHosts = LinkedHashSet<String>()
    private val privateQuarantinedHosts = LinkedHashSet<String>()
    private val privateSiteExceptions = LinkedHashSet<String>()

    @Volatile
    private var seedTrackerCount: Int = 0

    @Volatile
    private var cookieOnlyProtectedCount: Int = 0

    @Volatile
    private var installed: Boolean = false

    @Volatile
    private var activePort: Port? = null

    private val _state = MutableStateFlow(AdaptiveBlockerState())
    val state: StateFlow<AdaptiveBlockerState> = _state.asStateFlow()

    private val _pageEventsVersion = MutableStateFlow(0L)
    val pageEventsVersion: StateFlow<Long> = _pageEventsVersion.asStateFlow()

    private val _activityLog = MutableStateFlow<List<GhostActivityEntry>>(emptyList())
    val activityLog: StateFlow<List<GhostActivityEntry>> = _activityLog.asStateFlow()

    private val messageHandler = object : MessageHandler {
        override fun onPortConnected(port: Port) {
            activePort = port
            if (!storage.isLoaded) {
                return
            }
            val msg = buildSyncJson(resetSightings = false)
            if (Looper.myLooper() == Looper.getMainLooper()) {
                port.postMessage(msg)
            } else {
                mainHandler.post { port.postMessage(msg) }
            }
        }

        override fun onPortDisconnected(port: Port) {
            if (activePort == port) {
                activePort = null
            }
        }

        override fun onPortMessage(message: Any, port: Port) {
            val payload = message as? JSONObject ?: return
            when (payload.optString("type")) {
                "blockedEvent" -> handleBlockedEvent(payload)
                "blockedBatch" -> {
                    val events = payload.optJSONArray("events") ?: return
                    var updated = false
                    for (i in 0 until events.length()) {
                        val item = events.optJSONObject(i) ?: continue
                        if (recordBlockedEvent(item)) {
                            updated = true
                        }
                    }
                    if (updated) {
                        bumpPageEvents()
                        refreshState()
                    }
                }
                "linkCleaned" -> {
                    val isPrivate = payload.optBoolean("isPrivate", false)
                    storage.recordLinkCleaned(isPrivate = isPrivate)
                    if (!isPrivate) {
                        val kind = payload.optString("kind", "params")
                        val host = normalizeHost(payload.optString("host"))
                        val activityType = if (kind == "redirect") {
                            GhostActivityType.REDIRECT_UNWRAPPED
                        } else {
                            GhostActivityType.LINK_CLEANED
                        }
                        appendActivityEntry(
                            pageHost = host,
                            targetDomain = host,
                            action = TrackerAction.ALLOW,
                            source = if (kind == "redirect") "REDIRECT" else "LINK",
                            category = AdaptiveTrackerCategory.TRACKING_CONTENT,
                            type = activityType,
                        )
                    }
                    refreshState()
                }
                "pageNavigation" -> handlePageNavigation(payload)
                "sighting" -> handleSighting(payload)
                "learned" -> handleLearned(payload)
            }
        }
    }

    init {
        loadSeedCountAsync()
        storage.loadAsync {
            refreshState()
            pushSyncState(resetSightings = false)
        }
    }

    fun install(runtime: WebExtensionRuntime) {
        if (installed) return
        installed = true
        extensionController.registerBackgroundMessageHandler(messageHandler)
        extensionController.install(
            runtime = runtime,
            onSuccess = {
                logger.info("Installed GhostVision built-in extension")
                pushSyncState(resetSightings = false)
            },
            onError = { throwable ->
                installed = false
                logger.error("Failed to install GhostVision extension", throwable)
            },
        )
    }

    fun onRedShieldTriggered(host: String?, isPrivate: Boolean, sessionId: String? = null) {
        val cleanHost = normalizeHost(host)
        if (cleanHost.isEmpty()) return
        val shouldAutoLockdown = storage.isEnabled() && storage.isAutoLockdownEnabled()
        synchronized(lockdownLock) {
            if (isPrivate) {
                privateQuarantinedHosts.remove(cleanHost)
                if (privateQuarantinedHosts.size >= MAX_PRIVATE_QUARANTINED_HOSTS) {
                    val oldest = privateQuarantinedHosts.firstOrNull()
                    if (oldest != null) privateQuarantinedHosts.remove(oldest)
                }
                privateQuarantinedHosts.add(cleanHost)
                if (shouldAutoLockdown) {
                    autoPrivateLockdownActive = true
                    autoPrivateLockdownSessionId = sessionId
                }
            } else {
                normalQuarantinedHosts.remove(cleanHost)
                if (normalQuarantinedHosts.size >= MAX_NORMAL_QUARANTINED_HOSTS) {
                    val oldest = normalQuarantinedHosts.firstOrNull()
                    if (oldest != null) normalQuarantinedHosts.remove(oldest)
                }
                normalQuarantinedHosts.add(cleanHost)
                if (shouldAutoLockdown) {
                    autoNormalLockdownActive = true
                    autoNormalLockdownSessionId = sessionId
                    normalLockdownTriggerHost = cleanHost
                }
            }
        }
        refreshState()
        bumpPageEvents()
        pushSyncState(resetSightings = false)
    }

    fun releaseAutoLockdownForSession(sessionId: String?) {
        var changed = false
        synchronized(lockdownLock) {
            if (
                autoNormalLockdownActive &&
                (sessionId == null || autoNormalLockdownSessionId == null || autoNormalLockdownSessionId == sessionId)
            ) {
                autoNormalLockdownActive = false
                autoNormalLockdownSessionId = null
                if (!manualLockdownActive) {
                    normalLockdownTriggerHost = null
                }
                changed = true
            }
            if (
                autoPrivateLockdownActive &&
                (sessionId == null || autoPrivateLockdownSessionId == null || autoPrivateLockdownSessionId == sessionId)
            ) {
                autoPrivateLockdownActive = false
                autoPrivateLockdownSessionId = null
                changed = true
            }
        }
        if (changed) {
            refreshState()
            bumpPageEvents()
            pushSyncState(resetSightings = false)
        }
    }

    fun releaseAutoLockdownIfLeft(
        activeSessionId: String?,
        isActiveSessionBlocked: Boolean,
        isPrivate: Boolean,
    ) {
        var changed = false
        synchronized(lockdownLock) {
            if (isPrivate) {
                if (
                    autoPrivateLockdownActive &&
                    (activeSessionId == null || activeSessionId != autoPrivateLockdownSessionId || !isActiveSessionBlocked)
                ) {
                    autoPrivateLockdownActive = false
                    autoPrivateLockdownSessionId = null
                    changed = true
                }
            } else {
                if (
                    autoNormalLockdownActive &&
                    (activeSessionId == null || activeSessionId != autoNormalLockdownSessionId || !isActiveSessionBlocked)
                ) {
                    autoNormalLockdownActive = false
                    autoNormalLockdownSessionId = null
                    if (!manualLockdownActive) {
                        normalLockdownTriggerHost = null
                    }
                    changed = true
                }
            }
        }
        if (changed) {
            refreshState()
            bumpPageEvents()
            pushSyncState(resetSightings = false)
        }
    }

    fun setAutoLockdownOnRedShield(enabled: Boolean) {
        storage.setAutoLockdownOnRedShield(enabled)
        var cleared = false
        if (!enabled) {
            synchronized(lockdownLock) {
                if (autoNormalLockdownActive) {
                    autoNormalLockdownActive = false
                    autoNormalLockdownSessionId = null
                    if (!manualLockdownActive) {
                        normalLockdownTriggerHost = null
                    }
                    cleared = true
                }
                if (autoPrivateLockdownActive) {
                    autoPrivateLockdownActive = false
                    autoPrivateLockdownSessionId = null
                    cleared = true
                }
            }
        }
        refreshState()
        if (cleared) {
            bumpPageEvents()
            pushSyncState(resetSightings = false)
        }
    }

    fun setLockdownMode(active: Boolean, isPrivate: Boolean = false) {
        synchronized(lockdownLock) {
            if (isPrivate) {
                autoPrivateLockdownActive = active
                if (!active) {
                    autoPrivateLockdownSessionId = null
                }
            } else {
                manualLockdownActive = active
                if (!active) {
                    autoNormalLockdownActive = false
                    autoNormalLockdownSessionId = null
                    normalLockdownTriggerHost = null
                }
            }
        }
        refreshState()
        bumpPageEvents()
        pushSyncState(resetSightings = false)
    }

    fun removeQuarantinedHost(host: String) {
        val cleanHost = normalizeHost(host)
        if (cleanHost.isEmpty()) return
        val removed = synchronized(lockdownLock) {
            normalQuarantinedHosts.remove(cleanHost)
        }
        if (removed) {
            refreshState()
            bumpPageEvents()
            pushSyncState(resetSightings = false)
        }
    }

    fun clearQuarantinedHosts() {
        val hadEntries = synchronized(lockdownLock) {
            val nonEmpty = normalQuarantinedHosts.isNotEmpty()
            normalQuarantinedHosts.clear()
            nonEmpty
        }
        if (hadEntries) {
            refreshState()
            bumpPageEvents()
            pushSyncState(resetSightings = false)
        }
    }

    fun getBlockedLogsForHost(host: String?, isPrivate: Boolean): List<TrackerLog> {
        val cleanHost = normalizeHost(host)
        if (cleanHost.isEmpty()) return emptyList()
        val records = synchronized(recordsLock) {
            val map = if (isPrivate) privateBlockedByHost else normalBlockedByHost
            map[cleanHost]?.values?.toList().orEmpty()
        }
        return records
            .filterNot { record ->
                record.source.equals("LOCKDOWN", ignoreCase = true) &&
                    record.action == TrackerAction.COOKIE_BLOCK
            }
            .map { record ->
                if (record.action == TrackerAction.COOKIE_BLOCK ||
                    record.category == AdaptiveTrackerCategory.CROSS_SITE_TRACKING_COOKIES
                ) {
                    TrackerLog(
                        url = record.url,
                        blockedCategories = emptyList(),
                        cookiesHasBeenBlocked = true,
                    )
                } else {
                    TrackerLog(
                        url = record.url,
                        blockedCategories = listOf(record.category.toTrackingCategory()),
                        cookiesHasBeenBlocked = record.cookiesBlocked,
                    )
                }
            }
    }

    fun getBlockedLogsForUrl(url: String?, isPrivate: Boolean): List<TrackerLog> {
        if (url.isNullOrBlank()) return emptyList()
        val host = runCatching { url.toUri().host }.getOrNull()
        return getBlockedLogsForHost(host, isPrivate)
    }

    fun getPageDomainsForUrl(url: String?, isPrivate: Boolean): List<GhostVisionPageDomain> {
        if (url.isNullOrBlank()) return emptyList()
        val cleanHost = normalizeHost(runCatching { url.toUri().host }.getOrNull())
        if (cleanHost.isEmpty()) return emptyList()
        val records = synchronized(recordsLock) {
            val map = if (isPrivate) privateBlockedByHost else normalBlockedByHost
            map[cleanHost]?.values?.toList().orEmpty()
        }
        if (records.isEmpty()) return emptyList()
        val siteMap = _state.value.siteOverrides[cleanHost]
        val overrides = _state.value.userOverrides
        return records
            .groupBy { it.domain }
            .map { (domain, entries) ->
                val primary = entries.firstOrNull { it.action == TrackerAction.BLOCK } ?: entries.first()
                val siteOverrideAction = siteMap?.get(domain)
                val overrideAction = overrides[domain]
                when {
                    siteOverrideAction != null -> GhostVisionPageDomain(
                        domain = domain,
                        category = primary.category,
                        action = siteOverrideAction,
                        source = "SITE_USER",
                        isUserOverride = true,
                        isSiteScopedOverride = true,
                    )
                    overrideAction != null -> GhostVisionPageDomain(
                        domain = domain,
                        category = primary.category,
                        action = overrideAction,
                        source = "USER",
                        isUserOverride = true,
                        isSiteScopedOverride = false,
                    )
                    else -> GhostVisionPageDomain(
                        domain = domain,
                        category = primary.category,
                        action = primary.action,
                        source = primary.source,
                        isUserOverride = false,
                        isSiteScopedOverride = false,
                    )
                }
            }
            .sortedBy { it.domain }
    }

    fun clearPrivateEvents() {
        val hadEvents = synchronized(recordsLock) {
            val nonEmpty = privateBlockedByHost.isNotEmpty()
            privateBlockedByHost.clear()
            nonEmpty
        }
        val hadPrivateSecurity = synchronized(lockdownLock) {
            val changed =
                privateQuarantinedHosts.isNotEmpty() ||
                    privateSiteExceptions.isNotEmpty() ||
                    autoPrivateLockdownActive
            privateQuarantinedHosts.clear()
            privateSiteExceptions.clear()
            autoPrivateLockdownActive = false
            autoPrivateLockdownSessionId = null
            changed
        }
        if (hadEvents || hadPrivateSecurity) {
            bumpPageEvents()
        }
        refreshState()
        pushSyncState(resetSightings = false, clearPrivate = true)
    }

    fun setSiteException(host: String?, excepted: Boolean, isPrivate: Boolean = false) {
        val cleanHost = normalizeHost(host)
        if (cleanHost.isEmpty()) return
        if (isPrivate) {
            synchronized(lockdownLock) {
                if (excepted) {
                    privateSiteExceptions.remove(cleanHost)
                    if (privateSiteExceptions.size >= MAX_PRIVATE_QUARANTINED_HOSTS) {
                        val oldest = privateSiteExceptions.firstOrNull()
                        if (oldest != null) privateSiteExceptions.remove(oldest)
                    }
                    privateSiteExceptions.add(cleanHost)
                } else {
                    privateSiteExceptions.remove(cleanHost)
                }
            }
            bumpPageEvents()
            pushSyncState(resetSightings = false)
            return
        }
        storage.setSiteException(cleanHost, excepted)
        refreshState()
        pushSyncState(resetSightings = false)
    }

    fun setEnabled(enabled: Boolean) {
        storage.setEnabled(enabled)
        refreshState()
        pushSyncState(resetSightings = false)
    }

    fun setLearningEnabled(enabled: Boolean) {
        storage.setLearningEnabled(enabled)
        refreshState()
        pushSyncState(resetSightings = false)
    }

    fun setStrictMode(strict: Boolean) {
        storage.setStrictMode(strict)
        refreshState()
        pushSyncState(resetSightings = false)
    }

    fun setStripLinkTrackers(enabled: Boolean) {
        storage.setStripLinkTrackers(enabled)
        refreshState()
        pushSyncState(resetSightings = false)
    }

    fun setCnameUncloaking(enabled: Boolean) {
        storage.setCnameUncloaking(enabled)
        refreshState()
        pushSyncState(resetSightings = false)
    }

    fun setUseSurrogates(enabled: Boolean) {
        storage.setUseSurrogates(enabled)
        refreshState()
        pushSyncState(resetSightings = false)
    }

    fun setStripFirstPartyTrackingCookies(enabled: Boolean) {
        storage.setStripFirstPartyTrackingCookies(enabled)
        refreshState()
        pushSyncState(resetSightings = false)
    }

    fun setBlockThirdPartyBeacons(enabled: Boolean) {
        storage.setBlockThirdPartyBeacons(enabled)
        refreshState()
        pushSyncState(resetSightings = false)
    }

    fun setStripCrossSiteReferrers(enabled: Boolean) {
        storage.setStripCrossSiteReferrers(enabled)
        refreshState()
        pushSyncState(resetSightings = false)
    }

    fun setWebrtcStrictProtection(enabled: Boolean) {
        storage.setWebrtcStrictProtection(enabled)
        refreshState()
        pushSyncState(resetSightings = false)
    }

    fun setSiteCompatibilityMode(host: String?, enabled: Boolean) {
        val cleanHost = AdaptiveTrackerBlockerStorage.extractDomain(host)
        if (cleanHost.isEmpty()) return
        storage.setSiteCompatibilityMode(cleanHost, enabled)
        refreshState()
        bumpPageEvents()
        pushSyncState(resetSightings = false)
    }

    fun setSiteDomainOverride(siteHost: String?, domain: String, action: TrackerAction) {
        val cleanSite = AdaptiveTrackerBlockerStorage.extractDomain(siteHost)
        if (cleanSite.isEmpty()) return
        storage.setSiteDomainOverride(cleanSite, domain, action)
        refreshState()
        bumpPageEvents()
        pushSyncState(resetSightings = false)
    }

    fun removeSiteDomainOverride(siteHost: String?, domain: String) {
        val cleanSite = AdaptiveTrackerBlockerStorage.extractDomain(siteHost)
        if (cleanSite.isEmpty()) return
        storage.removeSiteDomainOverride(cleanSite, domain)
        refreshState()
        bumpPageEvents()
        pushSyncState(resetSightings = false)
    }

    fun setUserOverride(domain: String, action: TrackerAction) {
        storage.setUserOverride(domain, action)
        refreshState()
        bumpPageEvents()
        pushSyncState(resetSightings = false)
    }

    fun removeUserOverride(domain: String) {
        storage.removeUserOverride(domain)
        refreshState()
        bumpPageEvents()
        pushSyncState(resetSightings = false)
    }

    fun resetLearnedTrackers() {
        storage.resetLearnedTrackers()
        refreshState()
        pushSyncState(resetSightings = true)
    }

    fun exportRulesJson(): String = storage.exportRulesJson()

    fun importRulesJson(raw: String, replaceExisting: Boolean): AdaptiveImportResult? {
        val result = storage.importRulesJson(raw = raw, replaceExisting = replaceExisting) ?: return null
        refreshState()
        bumpPageEvents()
        pushSyncState(resetSightings = false)
        return result
    }

    fun weeklyTrackerCategories(): List<TrackersBlockedCategory> {
        val counts = storage.weeklyCountsByCategory()
        return listOf(
            TrackersBlockedCategory(
                icon = iconsR.drawable.mozac_ic_cookies_24,
                name = R.plurals.trackers_blocked_panel_num_cross_site_cookies,
                count = counts[AdaptiveTrackerCategory.CROSS_SITE_TRACKING_COOKIES] ?: 0,
                category = AdaptiveTrackerCategory.CROSS_SITE_TRACKING_COOKIES.toDashboardCategory(),
            ),
            TrackersBlockedCategory(
                icon = iconsR.drawable.mozac_ic_social_tracker_24,
                name = R.plurals.trackers_blocked_panel_num_social_media_trackers,
                count = counts[AdaptiveTrackerCategory.SOCIAL_MEDIA_TRACKERS] ?: 0,
                category = AdaptiveTrackerCategory.SOCIAL_MEDIA_TRACKERS.toDashboardCategory(),
            ),
            TrackersBlockedCategory(
                icon = iconsR.drawable.mozac_ic_cryptominer_24,
                name = R.plurals.trackers_blocked_panel_num_cryptominers,
                count = counts[AdaptiveTrackerCategory.CRYPTOMINERS] ?: 0,
                category = AdaptiveTrackerCategory.CRYPTOMINERS.toDashboardCategory(),
            ),
            TrackersBlockedCategory(
                icon = iconsR.drawable.mozac_ic_fingerprinter_24,
                name = R.plurals.trackers_blocked_panel_num_fingerprinters,
                count = counts[AdaptiveTrackerCategory.FINGERPRINTERS] ?: 0,
                category = AdaptiveTrackerCategory.FINGERPRINTERS.toDashboardCategory(),
            ),
            TrackersBlockedCategory(
                icon = iconsR.drawable.mozac_ic_image_24,
                name = R.plurals.trackers_blocked_panel_num_trackers_2,
                count = counts[AdaptiveTrackerCategory.TRACKING_CONTENT] ?: 0,
                category = AdaptiveTrackerCategory.TRACKING_CONTENT.toDashboardCategory(),
            ),
        )
    }

    fun totalBlockedCount(): Long = storage.totalBlocked()

    fun earliestTrackingDate(): Long? = storage.earliestTrackingDateMs()

    /**
     * Records a link cleaned outside the WebExtension (copy or share).
     * Private tabs only update aggregate-free state and never append to the live activity log.
     */
    fun recordExternalLinkCleaned(cleanedUrl: String, isPrivate: Boolean) {
        storage.recordLinkCleaned(isPrivate = isPrivate)
        if (!isPrivate) {
            val host = normalizeHost(
                try {
                    cleanedUrl.toUri().host
                } catch (_: Exception) {
                    null
                },
            )
            appendActivityEntry(
                pageHost = host,
                targetDomain = host,
                action = TrackerAction.ALLOW,
                source = "COPY_SHARE",
                category = AdaptiveTrackerCategory.TRACKING_CONTENT,
                type = GhostActivityType.LINK_CLEANED,
            )
        }
        refreshState()
    }

    /**
     * Clears the ephemeral in-memory GhostVision activity log.
     */
    fun clearActivityLog() {
        synchronized(recordsLock) {
            activityLogDeque.clear()
        }
        _activityLog.value = emptyList()
    }

    private fun appendActivityEntry(
        pageHost: String,
        targetDomain: String,
        action: TrackerAction,
        source: String,
        category: AdaptiveTrackerCategory,
        type: GhostActivityType,
    ) {
        val snapshot = synchronized(recordsLock) {
            val entry = GhostActivityEntry(
                id = nextActivityId++,
                timestampMs = System.currentTimeMillis(),
                pageHost = pageHost,
                targetDomain = targetDomain,
                action = action,
                source = source,
                category = category,
                type = type,
            )
            activityLogDeque.addFirst(entry)
            while (activityLogDeque.size > MAX_ACTIVITY_LOG_ENTRIES) {
                activityLogDeque.removeLast()
            }
            activityLogDeque.toList()
        }
        _activityLog.value = snapshot
    }

    private fun handleBlockedEvent(payload: JSONObject) {
        if (recordBlockedEvent(payload)) {
            bumpPageEvents()
            refreshState()
        }
    }

    private fun recordBlockedEvent(payload: JSONObject): Boolean {
        val host = normalizeHost(payload.optString("host"))
        val url = payload.optString("url")
        val domain = normalizeHost(payload.optString("domain"))
        if (host.isEmpty() || url.isEmpty() || domain.isEmpty()) {
            return false
        }
        val category = AdaptiveTrackerCategory.fromName(payload.optString("category"))
        val action = TrackerAction.fromName(payload.optString("action")) ?: TrackerAction.BLOCK
        val source = payload.optString("source", "SEED")
        val cookiesBlocked = payload.optBoolean("cookiesBlocked", false)
        val isPrivate = payload.optBoolean("isPrivate", false)

        val record = BlockedTrackerRecord(
            url = url,
            domain = domain,
            category = category,
            action = action,
            source = source,
            cookiesBlocked = cookiesBlocked,
        )

        val isNewForHost = synchronized(recordsLock) {
            val map = if (isPrivate) privateBlockedByHost else normalBlockedByHost
            val maxHosts = if (isPrivate) MAX_PRIVATE_HOSTS else MAX_NORMAL_HOSTS
            var hostBucket = map.remove(host)
            if (hostBucket == null) {
                if (map.size >= maxHosts) {
                    val oldestHost = map.keys.firstOrNull()
                    if (oldestHost != null) {
                        map.remove(oldestHost)
                    }
                }
                hostBucket = LinkedHashMap()
            }
            map[host] = hostBucket
            val key = "${record.domain}|${record.action.name}"
            val existed = hostBucket.containsKey(key)
            if (!existed && hostBucket.size >= MAX_RECORDS_PER_HOST) {
                val oldestRecord = hostBucket.keys.firstOrNull()
                if (oldestRecord != null) {
                    hostBucket.remove(oldestRecord)
                }
            }
            hostBucket[key] = record
            !existed
        }

        if (isNewForHost) {
            storage.recordBlockedStat(category = category, source = source, isPrivate = isPrivate)
            if (!isPrivate) {
                val activityType = when {
                    source == "CNAME" -> GhostActivityType.CNAME_UNCLOAKED
                    source == "SURROGATE" -> GhostActivityType.SURROGATE
                    source == "LOCKDOWN" -> GhostActivityType.LOCKDOWN_BLOCKED
                    action == TrackerAction.COOKIE_BLOCK -> GhostActivityType.COOKIE_STRIPPED
                    else -> GhostActivityType.BLOCKED
                }
                appendActivityEntry(
                    pageHost = host,
                    targetDomain = domain,
                    action = action,
                    source = source,
                    category = category,
                    type = activityType,
                )
            }
        }
        return isNewForHost
    }

    private fun handlePageNavigation(payload: JSONObject) {
        val host = normalizeHost(payload.optString("host"))
        if (host.isEmpty()) return
        val isPrivate = payload.optBoolean("isPrivate", false)
        val removed = synchronized(recordsLock) {
            val map = if (isPrivate) privateBlockedByHost else normalBlockedByHost
            map.remove(host) != null
        }
        if (removed) {
            bumpPageEvents()
        }
    }

    private fun handleSighting(payload: JSONObject) {
        val domain = payload.optString("domain")
        val hash = payload.optString("hash")
        storage.recordSighting(domain = domain, hash = hash)
        refreshState()
    }

    private fun handleLearned(payload: JSONObject) {
        val domain = payload.optString("domain")
        val category = AdaptiveTrackerCategory.fromName(payload.optString("category"))
        val action = TrackerAction.fromName(payload.optString("action")) ?: TrackerAction.COOKIE_BLOCK
        val distinctSites = payload.optInt("distinctSites", 3)
        storage.recordLearned(
            domain = domain,
            category = category,
            action = action,
            distinctSites = distinctSites,
        )
        refreshState()
    }

    private fun refreshState() {
        val normalLockdown: Boolean
        val privateLockdown: Boolean
        val triggerHost: String?
        val normalQuarantine: Set<String>
        synchronized(lockdownLock) {
            normalLockdown = manualLockdownActive || autoNormalLockdownActive
            privateLockdown = autoPrivateLockdownActive
            triggerHost = normalLockdownTriggerHost
            normalQuarantine = normalQuarantinedHosts.toSet()
        }
        _state.value = storage.snapshotState(
            seedTrackerCount = seedTrackerCount,
            cookieOnlyProtectedCount = cookieOnlyProtectedCount,
            lockdownModeActive = normalLockdown,
            privateLockdownActive = privateLockdown,
            lockdownTriggerHost = triggerHost,
            quarantinedHosts = normalQuarantine,
        )
    }

    private fun bumpPageEvents() {
        _pageEventsVersion.update { it + 1L }
    }

    private fun buildSyncJson(
        resetSightings: Boolean,
        clearPrivate: Boolean = false,
    ): JSONObject {
        val normalLockdown: Boolean
        val privateLockdown: Boolean
        val normalQuarantine: Set<String>
        val privateQuarantine: Set<String>
        val privateExceptions: Set<String>
        synchronized(lockdownLock) {
            normalLockdown = manualLockdownActive || autoNormalLockdownActive
            privateLockdown = autoPrivateLockdownActive
            normalQuarantine = normalQuarantinedHosts.toSet()
            privateQuarantine = privateQuarantinedHosts.toSet()
            privateExceptions = privateSiteExceptions.toSet()
        }
        return storage.toExtensionSyncJson(
            resetSightings = resetSightings,
            clearPrivate = clearPrivate,
            lockdownNormal = normalLockdown,
            lockdownPrivate = privateLockdown,
            quarantinedNormal = normalQuarantine,
            quarantinedPrivate = privateQuarantine,
            siteExceptionsPrivate = privateExceptions,
        )
    }

    private fun pushSyncState(
        resetSightings: Boolean,
        clearPrivate: Boolean = false,
    ) {
        val msg = buildSyncJson(resetSightings = resetSightings, clearPrivate = clearPrivate)
        val send = {
            val port = activePort
            if (port != null) {
                port.postMessage(msg)
            } else if (extensionController.portConnected(null)) {
                extensionController.sendBackgroundMessage(msg)
            }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            send()
        } else {
            mainHandler.post(send)
        }
    }

    private fun loadSeedCountAsync() {
        ioScope.launch {
            var blockedCount = 0
            var cookieOnlyCount = 0
            try {
                val raw = context.assets.open(SEED_ASSET_PATH).bufferedReader().use { it.readText() }
                val root = JSONObject(raw)
                blockedCount = root.optJSONObject("blocked")?.length() ?: 0
                cookieOnlyCount = root.optJSONArray("cookieOnly")?.length() ?: 0
            } catch (_: Exception) {
                blockedCount = 0
                cookieOnlyCount = 0
            }
            seedTrackerCount = blockedCount
            cookieOnlyProtectedCount = cookieOnlyCount
            refreshState()
        }
    }

    private fun normalizeHost(raw: String?): String =
        raw?.trim()?.lowercase(Locale.ROOT)?.trimEnd('.').orEmpty()

    companion object {
        const val EXTENSION_ID = "adaptive-tracker-blocker@fragmentedfox.org"
        const val EXTENSION_URL = "resource://android/assets/extensions/adaptive-tracker-blocker/"
        const val PORT_NAME = "fragmentedfoxAdaptiveBlocker"
        private const val SEED_ASSET_PATH = "extensions/adaptive-tracker-blocker/seed-trackers.json"
        private const val MAX_NORMAL_HOSTS = 48
        private const val MAX_PRIVATE_HOSTS = 32
        private const val MAX_RECORDS_PER_HOST = 128
        private const val MAX_NORMAL_QUARANTINED_HOSTS = 128
        private const val MAX_PRIVATE_QUARANTINED_HOSTS = 64
        private const val MAX_ACTIVITY_LOG_ENTRIES = 100
    }
}
