/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.trackingprotection.adaptive

import android.content.Context
import android.util.AtomicFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileNotFoundException
import java.security.SecureRandom
import java.util.Locale

/**
 * Persists GhostVision rules, expiring salted sighting hashes, user overrides,
 * site exceptions, and aggregate impact stats in an [AtomicFile] inside app-private storage.
 */
class AdaptiveTrackerBlockerStorage(
    private val context: Context,
    private val file: File = File(context.filesDir, STORAGE_FILE_NAME),
) {
    private val atomicFile = AtomicFile(file)
    private val stateLock = Any()
    private val fileLock = Any()
    private val secureRandom = SecureRandom()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private var pendingPersistJob: Job? = null

    @Volatile
    var isLoaded: Boolean = false
        private set

    private var enabled: Boolean = true
    private var learningEnabled: Boolean = true
    private var strictMode: Boolean = false
    private var stripLinkTrackers: Boolean = true
    private var autoLockdownOnRedShield: Boolean = true
    private var cnameUncloaking: Boolean = true
    private var useSurrogates: Boolean = true
    private var stripFirstPartyTrackingCookies: Boolean = true
    private var blockThirdPartyBeacons: Boolean = true
    private var stripCrossSiteReferrers: Boolean = false
    private var webrtcStrictProtection: Boolean = true
    private var salt: String = generateSalt()
    private val learnedTrackers = LinkedHashMap<String, LearnedTrackerEntry>()
    private val userOverrides = LinkedHashMap<String, TrackerAction>()
    private val siteOverrides = LinkedHashMap<String, LinkedHashMap<String, TrackerAction>>()
    private val siteExceptions = LinkedHashSet<String>()
    private val compatibilitySites = LinkedHashSet<String>()
    private val sightings = LinkedHashMap<String, CandidateSightings>()
    private val dailyStats = LinkedHashMap<Long, EnumMapCounts>()
    private var totalBlockedCount: Long = 0L
    private var seedBlockedCount: Long = 0L
    private var learnedBlockedCount: Long = 0L
    private var linksCleanedCount: Long = 0L
    private var lockdownBlockedCount: Long = 0L

    private class EnumMapCounts {
        val counts = HashMap<AdaptiveTrackerCategory, Int>()
    }

    private class CandidateSightings(
        val hashes: LinkedHashSet<String>,
        var lastSeenMs: Long,
    )

    fun loadAsync(onLoaded: () -> Unit) {
        ioScope.launch {
            synchronized(fileLock) {
                loadLocked()
            }
            onLoaded()
        }
    }

    fun isEnabled(): Boolean = synchronized(stateLock) {
        enabled
    }

    fun isAutoLockdownEnabled(): Boolean = synchronized(stateLock) {
        autoLockdownOnRedShield
    }

    fun snapshotState(
        seedTrackerCount: Int,
        cookieOnlyProtectedCount: Int = 0,
        lockdownModeActive: Boolean = false,
        privateLockdownActive: Boolean = false,
        lockdownTriggerHost: String? = null,
        quarantinedHosts: Set<String> = emptySet(),
    ): AdaptiveBlockerState = synchronized(stateLock) {
        pruneExpiredSightingsLocked(System.currentTimeMillis())
        val mergedList = buildList {
            for ((domain, action) in userOverrides) {
                val learned = learnedTrackers[domain]
                add(
                    LearnedTrackerEntry(
                        domain = domain,
                        category = learned?.category ?: AdaptiveTrackerCategory.TRACKING_CONTENT,
                        action = action,
                        distinctSites = learned?.distinctSites ?: 0,
                        learnedAtMs = learned?.learnedAtMs ?: 0L,
                        isUserOverride = true,
                    ),
                )
            }
            for ((domain, entry) in learnedTrackers) {
                if (domain !in userOverrides) {
                    add(entry)
                }
            }
        }.sortedWith(
            compareByDescending<LearnedTrackerEntry> { it.isUserOverride }
                .thenByDescending { it.learnedAtMs }
                .thenBy { it.domain },
        )

        val siteOverridesCopy = LinkedHashMap<String, Map<String, TrackerAction>>(siteOverrides.size)
        for ((siteHost, domainMap) in siteOverrides) {
            siteOverridesCopy[siteHost] = domainMap.toMap()
        }

        val weeklyTotal = weeklyCountsByCategoryLocked().values.sum()
        AdaptiveBlockerState(
            enabled = enabled,
            learningEnabled = learningEnabled,
            strictMode = strictMode,
            stripLinkTrackers = stripLinkTrackers,
            autoLockdownOnRedShield = autoLockdownOnRedShield,
            cnameUncloaking = cnameUncloaking,
            useSurrogates = useSurrogates,
            stripFirstPartyTrackingCookies = stripFirstPartyTrackingCookies,
            blockThirdPartyBeacons = blockThirdPartyBeacons,
            stripCrossSiteReferrers = stripCrossSiteReferrers,
            webrtcStrictProtection = webrtcStrictProtection,
            lockdownModeActive = lockdownModeActive,
            privateLockdownActive = privateLockdownActive,
            lockdownTriggerHost = lockdownTriggerHost,
            quarantinedHosts = quarantinedHosts,
            seedTrackerCount = seedTrackerCount,
            cookieOnlyProtectedCount = cookieOnlyProtectedCount,
            learnedTrackers = mergedList,
            userOverrides = userOverrides.toMap(),
            siteOverrides = siteOverridesCopy,
            siteExceptions = siteExceptions.toSet(),
            compatibilitySites = compatibilitySites.toSet(),
            sightingDomainCount = sightings.size,
            totalBlockedCount = totalBlockedCount,
            seedBlockedCount = seedBlockedCount,
            learnedBlockedCount = learnedBlockedCount,
            linksCleanedCount = linksCleanedCount,
            lockdownBlockedCount = lockdownBlockedCount,
            weeklyBlockedCount = weeklyTotal,
        )
    }

    fun setEnabled(value: Boolean) {
        val changed = synchronized(stateLock) {
            if (enabled == value) {
                false
            } else {
                enabled = value
                true
            }
        }
        if (changed) schedulePersist(immediate = true)
    }

    fun setLearningEnabled(value: Boolean) {
        val changed = synchronized(stateLock) {
            if (learningEnabled == value) {
                false
            } else {
                learningEnabled = value
                true
            }
        }
        if (changed) schedulePersist(immediate = true)
    }

    fun setStrictMode(value: Boolean) {
        val changed = synchronized(stateLock) {
            if (strictMode == value) {
                false
            } else {
                strictMode = value
                true
            }
        }
        if (changed) schedulePersist(immediate = true)
    }

    fun setStripLinkTrackers(value: Boolean) {
        val changed = synchronized(stateLock) {
            if (stripLinkTrackers == value) {
                false
            } else {
                stripLinkTrackers = value
                true
            }
        }
        if (changed) schedulePersist(immediate = true)
    }

    fun setAutoLockdownOnRedShield(value: Boolean) {
        val changed = synchronized(stateLock) {
            if (autoLockdownOnRedShield == value) {
                false
            } else {
                autoLockdownOnRedShield = value
                true
            }
        }
        if (changed) schedulePersist(immediate = true)
    }

    fun setCnameUncloaking(value: Boolean) {
        val changed = synchronized(stateLock) {
            if (cnameUncloaking == value) false else {
                cnameUncloaking = value
                true
            }
        }
        if (changed) schedulePersist(immediate = true)
    }

    fun setUseSurrogates(value: Boolean) {
        val changed = synchronized(stateLock) {
            if (useSurrogates == value) false else {
                useSurrogates = value
                true
            }
        }
        if (changed) schedulePersist(immediate = true)
    }

    fun setStripFirstPartyTrackingCookies(value: Boolean) {
        val changed = synchronized(stateLock) {
            if (stripFirstPartyTrackingCookies == value) false else {
                stripFirstPartyTrackingCookies = value
                true
            }
        }
        if (changed) schedulePersist(immediate = true)
    }

    fun setBlockThirdPartyBeacons(value: Boolean) {
        val changed = synchronized(stateLock) {
            if (blockThirdPartyBeacons == value) false else {
                blockThirdPartyBeacons = value
                true
            }
        }
        if (changed) schedulePersist(immediate = true)
    }

    fun setStripCrossSiteReferrers(value: Boolean) {
        val changed = synchronized(stateLock) {
            if (stripCrossSiteReferrers == value) false else {
                stripCrossSiteReferrers = value
                true
            }
        }
        if (changed) schedulePersist(immediate = true)
    }

    fun setWebrtcStrictProtection(value: Boolean) {
        val changed = synchronized(stateLock) {
            if (webrtcStrictProtection == value) false else {
                webrtcStrictProtection = value
                true
            }
        }
        if (changed) schedulePersist(immediate = true)
    }

    fun setSiteCompatibilityMode(host: String, enabled: Boolean) {
        val cleanHost = extractDomain(host)
        if (!isValidDomain(cleanHost)) return
        val changed = synchronized(stateLock) {
            if (enabled) {
                if (cleanHost !in compatibilitySites && compatibilitySites.size >= MAX_SITE_EXCEPTIONS) {
                    val oldest = compatibilitySites.firstOrNull()
                    if (oldest != null) {
                        compatibilitySites.remove(oldest)
                    }
                }
                compatibilitySites.add(cleanHost)
            } else {
                compatibilitySites.remove(cleanHost)
            }
        }
        if (changed) schedulePersist(immediate = true)
    }

    fun setSiteDomainOverride(siteHost: String, domain: String, action: TrackerAction) {
        val cleanSite = extractDomain(siteHost)
        val cleanDomain = extractDomain(domain)
        if (!isValidDomain(cleanSite) || !isValidDomain(cleanDomain)) return
        synchronized(stateLock) {
            var siteMap = siteOverrides[cleanSite]
            if (siteMap == null) {
                if (siteOverrides.size >= MAX_SITE_OVERRIDE_SITES) {
                    val oldestSite = siteOverrides.keys.firstOrNull()
                    if (oldestSite != null) {
                        siteOverrides.remove(oldestSite)
                    }
                }
                siteMap = LinkedHashMap()
                siteOverrides[cleanSite] = siteMap
            }
            if (cleanDomain !in siteMap && siteMap.size >= MAX_OVERRIDES_PER_SITE) {
                val oldestDomain = siteMap.keys.firstOrNull()
                if (oldestDomain != null) {
                    siteMap.remove(oldestDomain)
                }
            }
            siteMap[cleanDomain] = action
        }
        schedulePersist(immediate = true)
    }

    fun removeSiteDomainOverride(siteHost: String, domain: String) {
        val cleanSite = extractDomain(siteHost)
        val cleanDomain = extractDomain(domain)
        if (cleanSite.isEmpty() || cleanDomain.isEmpty()) return
        val changed = synchronized(stateLock) {
            val siteMap = siteOverrides[cleanSite] ?: return@synchronized false
            val removed = siteMap.remove(cleanDomain) != null
            if (siteMap.isEmpty()) {
                siteOverrides.remove(cleanSite)
            }
            removed
        }
        if (changed) schedulePersist(immediate = true)
    }

    fun recordSighting(domain: String, hash: String) {
        val cleanDomain = normalizeDomain(domain)
        if (cleanDomain.isEmpty() || hash.isEmpty()) return
        val now = System.currentTimeMillis()
        val changed = synchronized(stateLock) {
            pruneExpiredSightingsLocked(now)
            if (cleanDomain in learnedTrackers) return@synchronized false
            val existing = sightings[cleanDomain]
            if (existing != null) {
                existing.lastSeenMs = now
                if (!existing.hashes.add(hash)) return@synchronized false
            } else {
                if (sightings.size >= MAX_SIGHTING_DOMAINS) {
                    val oldestKey = sightings.keys.firstOrNull()
                    if (oldestKey != null) {
                        sightings.remove(oldestKey)
                    }
                }
                sightings[cleanDomain] = CandidateSightings(
                    hashes = linkedSetOf(hash),
                    lastSeenMs = now,
                )
            }
            true
        }
        if (changed) schedulePersist(immediate = false)
    }

    fun recordLearned(
        domain: String,
        category: AdaptiveTrackerCategory,
        action: TrackerAction,
        distinctSites: Int,
    ) {
        val cleanDomain = normalizeDomain(domain)
        if (cleanDomain.isEmpty()) return
        synchronized(stateLock) {
            sightings.remove(cleanDomain)
            learnedTrackers.remove(cleanDomain)
            if (learnedTrackers.size >= MAX_LEARNED_TRACKERS) {
                val oldestKey = learnedTrackers.keys.firstOrNull()
                if (oldestKey != null) {
                    learnedTrackers.remove(oldestKey)
                }
            }
            learnedTrackers[cleanDomain] = LearnedTrackerEntry(
                domain = cleanDomain,
                category = category,
                action = action,
                distinctSites = distinctSites,
                learnedAtMs = System.currentTimeMillis(),
                isUserOverride = false,
            )
        }
        schedulePersist(immediate = false)
    }

    fun setUserOverride(domain: String, action: TrackerAction) {
        val cleanDomain = extractDomain(domain)
        if (!isValidDomain(cleanDomain)) return
        synchronized(stateLock) {
            userOverrides[cleanDomain] = action
        }
        schedulePersist(immediate = true)
    }

    fun removeUserOverride(domain: String) {
        val cleanDomain = normalizeDomain(domain)
        if (cleanDomain.isEmpty()) return
        val changed = synchronized(stateLock) {
            userOverrides.remove(cleanDomain) != null
        }
        if (changed) schedulePersist(immediate = true)
    }

    fun setSiteException(host: String, excepted: Boolean) {
        val cleanHost = normalizeDomain(host)
        if (cleanHost.isEmpty()) return
        val changed = synchronized(stateLock) {
            if (excepted) siteExceptions.add(cleanHost) else siteExceptions.remove(cleanHost)
        }
        if (changed) schedulePersist(immediate = true)
    }

    fun recordBlockedStat(
        category: AdaptiveTrackerCategory,
        source: String,
        isPrivate: Boolean,
    ) {
        if (isPrivate) return
        val day = currentDayEpoch()
        synchronized(stateLock) {
            totalBlockedCount += 1L
            when (source.uppercase(Locale.ROOT)) {
                "SEED" -> seedBlockedCount += 1L
                "LEARNED" -> learnedBlockedCount += 1L
                "LOCKDOWN", "QUARANTINE" -> lockdownBlockedCount += 1L
            }
            val dayBucket = dailyStats.getOrPut(day) { EnumMapCounts() }
            dayBucket.counts[category] = (dayBucket.counts[category] ?: 0) + 1
            pruneDailyStatsLocked(day)
        }
        schedulePersist(immediate = false)
    }

    fun recordLinkCleaned(isPrivate: Boolean) {
        if (isPrivate) return
        synchronized(stateLock) {
            linksCleanedCount += 1L
        }
        schedulePersist(immediate = false)
    }

    fun resetLearnedTrackers() {
        synchronized(stateLock) {
            learnedTrackers.clear()
            sightings.clear()
            salt = generateSalt()
        }
        schedulePersist(immediate = true)
    }

    fun exportRulesJson(): String = synchronized(stateLock) {
        JSONObject().apply {
            put("app", "FragmentedFox")
            put("feature", "GhostVision")
            put("version", 2)
            put("exportedAtMs", System.currentTimeMillis())

            val learnedObj = JSONObject()
            for ((domain, entry) in learnedTrackers) {
                learnedObj.put(
                    domain,
                    JSONObject().apply {
                        put("category", entry.category.name)
                        put("action", entry.action.name)
                        put("distinctSites", entry.distinctSites)
                        put("learnedAtMs", entry.learnedAtMs)
                    },
                )
            }
            put("learnedTrackers", learnedObj)

            val overridesObj = JSONObject()
            for ((domain, action) in userOverrides) {
                overridesObj.put(domain, action.name)
            }
            put("userOverrides", overridesObj)

            val siteOverridesObj = JSONObject()
            for ((siteHost, domainMap) in siteOverrides) {
                val mapObj = JSONObject()
                for ((domain, action) in domainMap) {
                    mapObj.put(domain, action.name)
                }
                siteOverridesObj.put(siteHost, mapObj)
            }
            put("siteOverrides", siteOverridesObj)

            val exceptionsArr = JSONArray()
            for (host in siteExceptions) {
                exceptionsArr.put(host)
            }
            put("siteExceptions", exceptionsArr)

            val compatArr = JSONArray()
            for (host in compatibilitySites) {
                compatArr.put(host)
            }
            put("compatibilitySites", compatArr)
        }.toString(2)
    }

    fun importRulesJson(raw: String, replaceExisting: Boolean): AdaptiveImportResult? {
        if (raw.encodeToByteArray().size > MAX_IMPORT_BYTES) {
            return null
        }
        val root = try {
            JSONObject(raw)
        } catch (_: Exception) {
            return null
        }

        val hasAnySection = root.has("learnedTrackers") ||
            root.has("userOverrides") ||
            root.has("siteOverrides") ||
            root.has("siteExceptions") ||
            root.has("compatibilitySites")
        if (!hasAnySection) {
            return null
        }

        val parsedLearned = LinkedHashMap<String, LearnedTrackerEntry>()
        root.optJSONObject("learnedTrackers")?.let { obj ->
            val keys = obj.keys()
            while (keys.hasNext() && parsedLearned.size < MAX_LEARNED_TRACKERS) {
                val rawKey = keys.next()
                val entryObj = obj.optJSONObject(rawKey) ?: continue
                val domain = extractDomain(rawKey)
                if (!isValidDomain(domain)) continue
                val action = TrackerAction.fromName(entryObj.optString("action")) ?: continue
                val category = AdaptiveTrackerCategory.fromName(entryObj.optString("category"))
                parsedLearned[domain] = LearnedTrackerEntry(
                    domain = domain,
                    category = category,
                    action = action,
                    distinctSites = entryObj.optInt("distinctSites", 3).coerceAtLeast(1),
                    learnedAtMs = entryObj.optLong("learnedAtMs", System.currentTimeMillis()).coerceAtLeast(0L),
                    isUserOverride = false,
                )
            }
        }

        val parsedOverrides = LinkedHashMap<String, TrackerAction>()
        root.optJSONObject("userOverrides")?.let { obj ->
            val keys = obj.keys()
            while (keys.hasNext() && parsedOverrides.size < MAX_USER_OVERRIDES) {
                val rawKey = keys.next()
                val action = TrackerAction.fromName(obj.optString(rawKey)) ?: continue
                val domain = extractDomain(rawKey)
                if (isValidDomain(domain)) {
                    parsedOverrides[domain] = action
                }
            }
        }

        val parsedSiteOverrides = LinkedHashMap<String, LinkedHashMap<String, TrackerAction>>()
        var parsedSiteOverrideCount = 0
        root.optJSONObject("siteOverrides")?.let { obj ->
            val siteKeys = obj.keys()
            while (siteKeys.hasNext() && parsedSiteOverrides.size < MAX_SITE_OVERRIDE_SITES) {
                val rawSite = siteKeys.next()
                val siteHost = extractDomain(rawSite)
                if (!isValidDomain(siteHost)) continue
                val mapObj = obj.optJSONObject(rawSite) ?: continue
                val domainMap = LinkedHashMap<String, TrackerAction>()
                val domKeys = mapObj.keys()
                while (domKeys.hasNext() && domainMap.size < MAX_OVERRIDES_PER_SITE) {
                    val rawDomain = domKeys.next()
                    val action = TrackerAction.fromName(mapObj.optString(rawDomain)) ?: continue
                    val domain = extractDomain(rawDomain)
                    if (isValidDomain(domain)) {
                        domainMap[domain] = action
                        parsedSiteOverrideCount++
                    }
                }
                if (domainMap.isNotEmpty()) {
                    parsedSiteOverrides[siteHost] = domainMap
                }
            }
        }

        val parsedExceptions = LinkedHashSet<String>()
        root.optJSONArray("siteExceptions")?.let { arr ->
            for (i in 0 until arr.length()) {
                if (parsedExceptions.size >= MAX_SITE_EXCEPTIONS) break
                val host = extractDomain(arr.optString(i))
                if (isValidDomain(host)) {
                    parsedExceptions.add(host)
                }
            }
        }

        val parsedCompatSites = LinkedHashSet<String>()
        root.optJSONArray("compatibilitySites")?.let { arr ->
            for (i in 0 until arr.length()) {
                if (parsedCompatSites.size >= MAX_SITE_EXCEPTIONS) break
                val host = extractDomain(arr.optString(i))
                if (isValidDomain(host)) {
                    parsedCompatSites.add(host)
                }
            }
        }

        synchronized(stateLock) {
            if (replaceExisting) {
                learnedTrackers.clear()
                userOverrides.clear()
                siteOverrides.clear()
                siteExceptions.clear()
                compatibilitySites.clear()
            }
            for ((domain, entry) in parsedLearned) {
                sightings.remove(domain)
                if (domain !in learnedTrackers && learnedTrackers.size >= MAX_LEARNED_TRACKERS) {
                    val oldestKey = learnedTrackers.keys.firstOrNull()
                    if (oldestKey != null) {
                        learnedTrackers.remove(oldestKey)
                    }
                }
                learnedTrackers[domain] = entry
            }
            userOverrides.putAll(parsedOverrides)
            for ((siteHost, incomingMap) in parsedSiteOverrides) {
                val target = siteOverrides.getOrPut(siteHost) { LinkedHashMap() }
                for ((domain, action) in incomingMap) {
                    if (domain !in target && target.size >= MAX_OVERRIDES_PER_SITE) break
                    target[domain] = action
                }
            }
            siteExceptions.addAll(parsedExceptions)
            compatibilitySites.addAll(parsedCompatSites)
        }
        schedulePersist(immediate = true)
        return AdaptiveImportResult(
            learnedCount = parsedLearned.size,
            overridesCount = parsedOverrides.size + parsedSiteOverrideCount,
            exceptionsCount = parsedExceptions.size + parsedCompatSites.size,
        )
    }

    fun weeklyCountsByCategory(): Map<AdaptiveTrackerCategory, Int> = synchronized(stateLock) {
        weeklyCountsByCategoryLocked()
    }

    fun totalBlocked(): Long = synchronized(stateLock) {
        totalBlockedCount
    }

    fun earliestTrackingDateMs(): Long? = synchronized(stateLock) {
        val minDay = dailyStats.keys.minOrNull() ?: return@synchronized null
        minDay * MILLIS_PER_DAY
    }

    fun toExtensionSyncJson(
        resetSightings: Boolean = false,
        clearPrivate: Boolean = false,
        lockdownNormal: Boolean = false,
        lockdownPrivate: Boolean = false,
        quarantinedNormal: Set<String> = emptySet(),
        quarantinedPrivate: Set<String> = emptySet(),
        siteExceptionsPrivate: Set<String> = emptySet(),
    ): JSONObject = synchronized(stateLock) {
        pruneExpiredSightingsLocked(System.currentTimeMillis())
        JSONObject().apply {
            put("type", "syncState")
            put("enabled", enabled)
            put("learningEnabled", learningEnabled)
            put("strictMode", strictMode)
            put("stripLinkTrackers", stripLinkTrackers)
            put("cnameUncloaking", cnameUncloaking)
            put("useSurrogates", useSurrogates)
            put("stripFirstPartyTrackingCookies", stripFirstPartyTrackingCookies)
            put("blockThirdPartyBeacons", blockThirdPartyBeacons)
            put("stripCrossSiteReferrers", stripCrossSiteReferrers)
            put("webrtcStrictProtection", webrtcStrictProtection)
            put("lockdownNormal", lockdownNormal)
            put("lockdownPrivate", lockdownPrivate)
            if (clearPrivate) {
                put("clearPrivate", true)
            }
            put("salt", salt)

            val learnedObj = JSONObject()
            for ((domain, entry) in learnedTrackers) {
                learnedObj.put(
                    domain,
                    JSONObject().apply {
                        put("action", entry.action.name)
                        put("category", entry.category.name)
                    },
                )
            }
            put("learnedRules", learnedObj)

            val overridesObj = JSONObject()
            for ((domain, action) in userOverrides) {
                overridesObj.put(domain, action.name)
            }
            put("userOverrides", overridesObj)

            val siteOverridesObj = JSONObject()
            for ((siteHost, domainMap) in siteOverrides) {
                val mapObj = JSONObject()
                for ((domain, action) in domainMap) {
                    mapObj.put(domain, action.name)
                }
                siteOverridesObj.put(siteHost, mapObj)
            }
            put("siteOverrides", siteOverridesObj)

            val exceptionsArr = JSONArray()
            for (host in siteExceptions) {
                exceptionsArr.put(host)
            }
            put("siteExceptions", exceptionsArr)

            val privateExceptionsArr = JSONArray()
            for (host in siteExceptionsPrivate.sorted()) {
                privateExceptionsArr.put(host)
            }
            put("privateSiteExceptions", privateExceptionsArr)

            val compatArr = JSONArray()
            for (host in compatibilitySites) {
                compatArr.put(host)
            }
            put("compatibilitySites", compatArr)

            val quarantinedNormalArr = JSONArray()
            for (host in quarantinedNormal) {
                quarantinedNormalArr.put(host)
            }
            put("quarantinedNormal", quarantinedNormalArr)

            val quarantinedPrivateArr = JSONArray()
            for (host in quarantinedPrivate) {
                quarantinedPrivateArr.put(host)
            }
            put("quarantinedPrivate", quarantinedPrivateArr)

            if (resetSightings) {
                put("resetSightings", true)
            } else {
                val sightingsObj = JSONObject()
                for ((domain, candidate) in sightings) {
                    val arr = JSONArray()
                    for (hash in candidate.hashes) {
                        arr.put(hash)
                    }
                    sightingsObj.put(domain, arr)
                }
                put("sightings", sightingsObj)
            }
        }
    }

    private fun weeklyCountsByCategoryLocked(): Map<AdaptiveTrackerCategory, Int> {
        val cutoff = currentDayEpoch() - (DAYS_PER_WEEK - 1)
        val totals = HashMap<AdaptiveTrackerCategory, Int>()
        for ((day, bucket) in dailyStats) {
            if (day >= cutoff) {
                for ((category, count) in bucket.counts) {
                    totals[category] = (totals[category] ?: 0) + count
                }
            }
        }
        return totals
    }

    private fun pruneDailyStatsLocked(today: Long) {
        val minKeep = today - (MAX_DAILY_DAYS - 1)
        val iterator = dailyStats.entries.iterator()
        while (iterator.hasNext()) {
            if (iterator.next().key < minKeep) {
                iterator.remove()
            }
        }
    }

    private fun pruneExpiredSightingsLocked(nowMs: Long) {
        val cutoff = nowMs - SIGHTING_EXPIRY_MS
        val iterator = sightings.entries.iterator()
        while (iterator.hasNext()) {
            if (iterator.next().value.lastSeenMs < cutoff) {
                iterator.remove()
            }
        }
    }

    private fun loadLocked() {
        try {
            val raw = try {
                atomicFile.openRead().use { it.readBytes().decodeToString() }
            } catch (_: FileNotFoundException) {
                return
            } catch (_: Exception) {
                return
            }

            val root = try {
                JSONObject(raw)
            } catch (_: Exception) {
                return
            }

            val now = System.currentTimeMillis()
            synchronized(stateLock) {
                enabled = root.optBoolean("enabled", true)
                learningEnabled = root.optBoolean("learningEnabled", true)
                strictMode = root.optBoolean("strictMode", false)
                stripLinkTrackers = root.optBoolean("stripLinkTrackers", true)
                autoLockdownOnRedShield = root.optBoolean("autoLockdownOnRedShield", true)
                cnameUncloaking = root.optBoolean("cnameUncloaking", true)
                useSurrogates = root.optBoolean("useSurrogates", true)
                stripFirstPartyTrackingCookies = root.optBoolean("stripFirstPartyTrackingCookies", true)
                blockThirdPartyBeacons = root.optBoolean("blockThirdPartyBeacons", true)
                stripCrossSiteReferrers = root.optBoolean("stripCrossSiteReferrers", false)
                webrtcStrictProtection = root.optBoolean("webrtcStrictProtection", true)
                val savedSalt = root.optString("salt", "")
                if (savedSalt.isNotEmpty()) {
                    salt = savedSalt
                }
                totalBlockedCount += root.optLong("totalBlockedCount", 0L).coerceAtLeast(0L)
                seedBlockedCount += root.optLong("seedBlockedCount", 0L).coerceAtLeast(0L)
                learnedBlockedCount += root.optLong("learnedBlockedCount", 0L).coerceAtLeast(0L)
                linksCleanedCount += root.optLong("linksCleanedCount", 0L).coerceAtLeast(0L)
                lockdownBlockedCount += root.optLong("lockdownBlockedCount", 0L).coerceAtLeast(0L)

                learnedTrackers.clear()
                root.optJSONObject("learnedTrackers")?.let { obj ->
                    val keys = obj.keys()
                    while (keys.hasNext() && learnedTrackers.size < MAX_LEARNED_TRACKERS) {
                        val rawKey = keys.next()
                        val entryObj = obj.optJSONObject(rawKey) ?: continue
                        val domain = normalizeDomain(rawKey)
                        if (domain.isEmpty()) continue
                        val action = TrackerAction.fromName(entryObj.optString("action")) ?: continue
                        val category = AdaptiveTrackerCategory.fromName(entryObj.optString("category"))
                        learnedTrackers[domain] = LearnedTrackerEntry(
                            domain = domain,
                            category = category,
                            action = action,
                            distinctSites = entryObj.optInt("distinctSites", 3),
                            learnedAtMs = entryObj.optLong("learnedAtMs", 0L),
                            isUserOverride = false,
                        )
                    }
                }

                userOverrides.clear()
                root.optJSONObject("userOverrides")?.let { obj ->
                    val keys = obj.keys()
                    while (keys.hasNext()) {
                        val rawKey = keys.next()
                        val action = TrackerAction.fromName(obj.optString(rawKey)) ?: continue
                        val domain = normalizeDomain(rawKey)
                        if (domain.isNotEmpty()) {
                            userOverrides[domain] = action
                        }
                    }
                }

                siteOverrides.clear()
                root.optJSONObject("siteOverrides")?.let { obj ->
                    val siteKeys = obj.keys()
                    while (siteKeys.hasNext() && siteOverrides.size < MAX_SITE_OVERRIDE_SITES) {
                        val rawSite = siteKeys.next()
                        val siteHost = normalizeDomain(rawSite)
                        if (siteHost.isEmpty()) continue
                        val mapObj = obj.optJSONObject(rawSite) ?: continue
                        val domainMap = LinkedHashMap<String, TrackerAction>()
                        val domKeys = mapObj.keys()
                        while (domKeys.hasNext() && domainMap.size < MAX_OVERRIDES_PER_SITE) {
                            val rawDomain = domKeys.next()
                            val action = TrackerAction.fromName(mapObj.optString(rawDomain)) ?: continue
                            val domain = normalizeDomain(rawDomain)
                            if (domain.isNotEmpty()) {
                                domainMap[domain] = action
                            }
                        }
                        if (domainMap.isNotEmpty()) {
                            siteOverrides[siteHost] = domainMap
                        }
                    }
                }

                siteExceptions.clear()
                root.optJSONArray("siteExceptions")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val host = normalizeDomain(arr.optString(i))
                        if (host.isNotEmpty()) {
                            siteExceptions.add(host)
                        }
                    }
                }

                compatibilitySites.clear()
                root.optJSONArray("compatibilitySites")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        if (compatibilitySites.size >= MAX_SITE_EXCEPTIONS) break
                        val host = normalizeDomain(arr.optString(i))
                        if (host.isNotEmpty()) {
                            compatibilitySites.add(host)
                        }
                    }
                }

                sightings.clear()
                root.optJSONObject("sightings")?.let { obj ->
                    val keys = obj.keys()
                    while (keys.hasNext() && sightings.size < MAX_SIGHTING_DOMAINS) {
                        val rawKey = keys.next()
                        val domain = normalizeDomain(rawKey)
                        if (domain.isEmpty()) continue
                        val legacyArr = obj.optJSONArray(rawKey)
                        val candidateObj = if (legacyArr == null) obj.optJSONObject(rawKey) else null
                        val arr = legacyArr ?: candidateObj?.optJSONArray("hashes") ?: continue
                        val lastSeenMs = candidateObj?.optLong("lastSeenMs", now) ?: now
                        val set = LinkedHashSet<String>()
                        for (i in 0 until arr.length()) {
                            val hash = arr.optString(i)
                            if (hash.isNotEmpty()) {
                                set.add(hash)
                            }
                        }
                        if (set.isNotEmpty()) {
                            sightings[domain] = CandidateSightings(hashes = set, lastSeenMs = lastSeenMs)
                        }
                    }
                    pruneExpiredSightingsLocked(now)
                }

                dailyStats.clear()
                root.optJSONObject("dailyStats")?.let { obj ->
                    val keys = obj.keys()
                    while (keys.hasNext()) {
                        val dayStr = keys.next()
                        val day = dayStr.toLongOrNull() ?: continue
                        val catObj = obj.optJSONObject(dayStr) ?: continue
                        val bucket = EnumMapCounts()
                        val catKeys = catObj.keys()
                        while (catKeys.hasNext()) {
                            val catKey = catKeys.next()
                            val cat = AdaptiveTrackerCategory.fromName(catKey)
                            val count = catObj.optInt(catKey, 0)
                            if (count > 0) {
                                bucket.counts[cat] = count
                            }
                        }
                        if (bucket.counts.isNotEmpty()) {
                            dailyStats[day] = bucket
                        }
                    }
                    pruneDailyStatsLocked(currentDayEpoch())
                }
            }
        } finally {
            isLoaded = true
        }
    }

    private fun serializeLocked(): String {
        val root = JSONObject().apply {
            put("version", 4)
            put("enabled", enabled)
            put("learningEnabled", learningEnabled)
            put("strictMode", strictMode)
            put("stripLinkTrackers", stripLinkTrackers)
            put("autoLockdownOnRedShield", autoLockdownOnRedShield)
            put("cnameUncloaking", cnameUncloaking)
            put("useSurrogates", useSurrogates)
            put("stripFirstPartyTrackingCookies", stripFirstPartyTrackingCookies)
            put("blockThirdPartyBeacons", blockThirdPartyBeacons)
            put("stripCrossSiteReferrers", stripCrossSiteReferrers)
            put("webrtcStrictProtection", webrtcStrictProtection)
            put("salt", salt)
            put("totalBlockedCount", totalBlockedCount)
            put("seedBlockedCount", seedBlockedCount)
            put("learnedBlockedCount", learnedBlockedCount)
            put("linksCleanedCount", linksCleanedCount)
            put("lockdownBlockedCount", lockdownBlockedCount)

            val learnedObj = JSONObject()
            for ((domain, entry) in learnedTrackers) {
                learnedObj.put(
                    domain,
                    JSONObject().apply {
                        put("category", entry.category.name)
                        put("action", entry.action.name)
                        put("distinctSites", entry.distinctSites)
                        put("learnedAtMs", entry.learnedAtMs)
                    },
                )
            }
            put("learnedTrackers", learnedObj)

            val overridesObj = JSONObject()
            for ((domain, action) in userOverrides) {
                overridesObj.put(domain, action.name)
            }
            put("userOverrides", overridesObj)

            val siteOverridesObj = JSONObject()
            for ((siteHost, domainMap) in siteOverrides) {
                val mapObj = JSONObject()
                for ((domain, action) in domainMap) {
                    mapObj.put(domain, action.name)
                }
                siteOverridesObj.put(siteHost, mapObj)
            }
            put("siteOverrides", siteOverridesObj)

            val exceptionsArr = JSONArray()
            for (host in siteExceptions) {
                exceptionsArr.put(host)
            }
            put("siteExceptions", exceptionsArr)

            val compatArr = JSONArray()
            for (host in compatibilitySites) {
                compatArr.put(host)
            }
            put("compatibilitySites", compatArr)

            val sightingsObj = JSONObject()
            for ((domain, candidate) in sightings) {
                val arr = JSONArray()
                for (hash in candidate.hashes) {
                    arr.put(hash)
                }
                sightingsObj.put(
                    domain,
                    JSONObject().apply {
                        put("hashes", arr)
                        put("lastSeenMs", candidate.lastSeenMs)
                    },
                )
            }
            put("sightings", sightingsObj)

            val statsObj = JSONObject()
            for ((day, bucket) in dailyStats) {
                val catObj = JSONObject()
                for ((category, count) in bucket.counts) {
                    catObj.put(category.name, count)
                }
                statsObj.put(day.toString(), catObj)
            }
            put("dailyStats", statsObj)
        }
        return root.toString()
    }

    private fun schedulePersist(immediate: Boolean) {
        ioScope.launch {
            pendingPersistJob?.cancel()
            pendingPersistJob = null
            if (immediate) {
                flushToDisk()
            } else {
                pendingPersistJob = ioScope.launch {
                    delay(PERSIST_DEBOUNCE_MS)
                    pendingPersistJob = null
                    flushToDisk()
                }
            }
        }
    }

    private fun flushToDisk() {
        val payload = synchronized(stateLock) {
            serializeLocked()
        }
        synchronized(fileLock) {
            val out = try {
                atomicFile.startWrite()
            } catch (_: Exception) {
                return
            }
            try {
                out.write(payload.encodeToByteArray())
                atomicFile.finishWrite(out)
            } catch (_: Exception) {
                atomicFile.failWrite(out)
            }
        }
    }

    private fun generateSalt(): String {
        val bytes = ByteArray(SALT_BYTES)
        secureRandom.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun currentDayEpoch(): Long = System.currentTimeMillis() / MILLIS_PER_DAY

    private fun normalizeDomain(raw: String?): String =
        raw?.trim()?.lowercase(Locale.ROOT)?.trimEnd('.').orEmpty()

    companion object {
        const val STORAGE_FILE_NAME = "adaptive_tracker_blocker.json"
        const val MAX_LEARNED_TRACKERS = 2000
        const val MAX_USER_OVERRIDES = 2000
        const val MAX_SITE_OVERRIDE_SITES = 500
        const val MAX_OVERRIDES_PER_SITE = 100
        const val MAX_SITE_EXCEPTIONS = 1000
        const val MAX_SIGHTING_DOMAINS = 1500
        const val MAX_DAILY_DAYS = 14
        const val MAX_IMPORT_BYTES = 512 * 1024
        private const val PERSIST_DEBOUNCE_MS = 1500L
        private const val DAYS_PER_WEEK = 7
        private const val SALT_BYTES = 32
        private const val MILLIS_PER_DAY = 86_400_000L
        private const val SIGHTING_EXPIRY_MS = 30L * MILLIS_PER_DAY
        private val DOMAIN_REGEX = Regex("^[a-z0-9.-]+$")

        fun extractDomain(raw: String?): String {
            var clean = raw?.trim().orEmpty()
            if (clean.isEmpty()) return ""
            if (clean.startsWith("https://", ignoreCase = true)) {
                clean = clean.substring(8)
            } else if (clean.startsWith("http://", ignoreCase = true)) {
                clean = clean.substring(7)
            }
            clean = clean.substringBefore('/').substringBefore('?').substringBefore('#')
            clean = clean.substringAfterLast('@').substringBefore(':')
            return clean.lowercase(Locale.ROOT).trimEnd('.')
        }

        fun isValidDomain(raw: String?): Boolean {
            val clean = extractDomain(raw)
            if (clean.isEmpty() || clean.length > 253) return false
            if (!clean.contains('.') || clean.contains("..")) return false
            if (clean.startsWith('.') || clean.startsWith('-') || clean.endsWith('-')) return false
            return DOMAIN_REGEX.matches(clean)
        }
    }
}
