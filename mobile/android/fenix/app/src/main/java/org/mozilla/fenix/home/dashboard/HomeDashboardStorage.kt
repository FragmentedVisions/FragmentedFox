/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.home.dashboard

import android.content.Context
import android.net.Uri
import android.util.AtomicFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

/**
 * Local atomic JSON storage for pinned browser-home apps and native widgets.
 */
class HomeDashboardStorage(appContext: Context) {
    private val atomicFile = AtomicFile(File(appContext.filesDir, STORAGE_FILE_NAME))
    private val stateLock = Any()
    private val fileLock = Any()
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _config = MutableStateFlow(loadSync())
    val config: StateFlow<HomeDashboardConfig> = _config.asStateFlow()

    fun isPinned(url: String): Boolean {
        val normalized = normalizeForCompare(url)
        return _config.value.pinnedApps.any { normalizeForCompare(it.url) == normalized }
    }

    fun pinApp(title: String, url: String, accentHex: String? = null): Boolean =
        pinAppResult(title, url, accentHex) == AppSaveResult.SAVED

    fun pinAppResult(title: String, url: String, accentHex: String? = null): AppSaveResult {
        val normalizedUrl = normalizeHttpUrl(url) ?: return AppSaveResult.INVALID_URL
        val resolvedTitle = title.trim().ifEmpty { deriveTitleFromUrl(normalizedUrl) }
        val targetCompare = normalizeForCompare(normalizedUrl)
        val cleanAccent = accentHex?.trim()?.takeIf { it.isNotEmpty() }

        return updateAndPersist { current ->
            val existingIndex = current.pinnedApps.indexOfFirst {
                normalizeForCompare(it.url) == targetCompare
            }
            if (existingIndex >= 0) {
                val updated = current.pinnedApps.toMutableList()
                val existing = updated[existingIndex]
                updated[existingIndex] = existing.copy(
                    title = resolvedTitle,
                    url = normalizedUrl,
                    accentHex = cleanAccent ?: existing.accentHex,
                )
                current.copy(pinnedApps = updated) to AppSaveResult.SAVED
            } else if (current.pinnedApps.size >= MAX_PINNED_APPS) {
                current to AppSaveResult.LIMIT_REACHED
            } else {
                val app = PinnedApp(
                    id = UUID.randomUUID().toString(),
                    title = resolvedTitle,
                    url = normalizedUrl,
                    accentHex = cleanAccent,
                )
                current.copy(pinnedApps = current.pinnedApps + app) to AppSaveResult.SAVED
            }
        }
    }

    fun unpinAppByUrl(url: String) {
        val targetCompare = normalizeForCompare(url)
        updateAndPersist { current ->
            val filtered = current.pinnedApps.filterNot {
                normalizeForCompare(it.url) == targetCompare
            }
            current.copy(pinnedApps = filtered) to Unit
        }
    }

    fun removeApp(id: String) {
        updateAndPersist { current ->
            current.copy(pinnedApps = current.pinnedApps.filterNot { it.id == id }) to Unit
        }
    }

    fun restoreAppAt(app: PinnedApp, index: Int) {
        updateAndPersist { current ->
            if (current.pinnedApps.any { it.id == app.id || normalizeForCompare(it.url) == normalizeForCompare(app.url) }) {
                current to Unit
            } else if (current.pinnedApps.size >= MAX_PINNED_APPS) {
                current to Unit
            } else {
                val list = current.pinnedApps.toMutableList()
                list.add(index.coerceIn(0, list.size), app)
                current.copy(pinnedApps = list) to Unit
            }
        }
    }

    fun updateApp(id: String, title: String, url: String, accentHex: String? = null): Boolean =
        updateAppResult(id, title, url, accentHex) == AppSaveResult.SAVED

    fun updateAppResult(id: String, title: String, url: String, accentHex: String? = null): AppSaveResult {
        val normalizedUrl = normalizeHttpUrl(url) ?: return AppSaveResult.INVALID_URL
        val targetCompare = normalizeForCompare(normalizedUrl)
        val resolvedTitle = title.trim().ifEmpty { deriveTitleFromUrl(normalizedUrl) }
        val cleanAccent = accentHex?.trim()?.takeIf { it.isNotEmpty() }
        return updateAndPersist { current ->
            val index = current.pinnedApps.indexOfFirst { it.id == id }
            if (index < 0) {
                current to AppSaveResult.INVALID_URL
            } else if (current.pinnedApps.any { it.id != id && normalizeForCompare(it.url) == targetCompare }) {
                current to AppSaveResult.DUPLICATE
            } else {
                val updated = current.pinnedApps.toMutableList()
                updated[index] = updated[index].copy(
                    title = resolvedTitle,
                    url = normalizedUrl,
                    accentHex = cleanAccent,
                )
                current.copy(pinnedApps = updated) to AppSaveResult.SAVED
            }
        }
    }

    fun moveApp(id: String, delta: Int) {
        if (delta == 0) return
        updateAndPersist { current ->
            val list = current.pinnedApps.toMutableList()
            val index = list.indexOfFirst { it.id == id }
            val target = index + delta
            if (index < 0 || target !in list.indices) {
                current to Unit
            } else {
                val item = list.removeAt(index)
                list.add(target, item)
                current.copy(pinnedApps = list) to Unit
            }
        }
    }

    fun addWidget(widget: HomeWidget): Boolean =
        addWidgetResult(widget) != WidgetAddResult.LIMIT_REACHED

    fun addWidgetResult(widget: HomeWidget): WidgetAddResult {
        return updateAndPersist { current ->
            if (current.widgets.size >= MAX_WIDGETS) {
                current to WidgetAddResult.LIMIT_REACHED
            } else if (isDuplicateWidget(current.widgets, widget)) {
                current to WidgetAddResult.DUPLICATE
            } else {
                current.copy(widgets = current.widgets + widget) to WidgetAddResult.ADDED
            }
        }
    }

    fun updateWidget(widget: HomeWidget) {
        updateAndPersist { current ->
            val index = current.widgets.indexOfFirst { it.id == widget.id }
            if (index < 0) {
                current to Unit
            } else {
                val updated = current.widgets.toMutableList()
                updated[index] = widget
                current.copy(widgets = updated) to Unit
            }
        }
    }

    fun removeWidget(id: String) {
        updateAndPersist { current ->
            current.copy(widgets = current.widgets.filterNot { it.id == id }) to Unit
        }
    }

    fun restoreWidgetAt(widget: HomeWidget, index: Int) {
        updateAndPersist { current ->
            if (current.widgets.any { it.id == widget.id } || current.widgets.size >= MAX_WIDGETS) {
                current to Unit
            } else {
                val list = current.widgets.toMutableList()
                list.add(index.coerceIn(0, list.size), widget)
                current.copy(widgets = list) to Unit
            }
        }
    }

    fun moveWidget(id: String, delta: Int) {
        if (delta == 0) return
        updateAndPersist { current ->
            val list = current.widgets.toMutableList()
            val index = list.indexOfFirst { it.id == id }
            val target = index + delta
            if (index < 0 || target !in list.indices) {
                current to Unit
            } else {
                val item = list.removeAt(index)
                list.add(target, item)
                current.copy(widgets = list) to Unit
            }
        }
    }

    fun exportToJson(): String = serializeConfig(_config.value)

    fun importFromJson(rawJson: String, replace: Boolean): DashboardImportResult {
        val bytes = rawJson.toByteArray(Charsets.UTF_8)
        if (bytes.size > MAX_IMPORT_BYTES) {
            return DashboardImportResult(success = false)
        }
        val parsed = try {
            parseConfig(rawJson)
        } catch (_: JSONException) {
            return DashboardImportResult(success = false)
        } catch (_: IllegalArgumentException) {
            return DashboardImportResult(success = false)
        }

        return updateAndPersist { current ->
            val baseApps = if (replace) emptyList() else current.pinnedApps
            val seenAppUrls = baseApps.map { normalizeForCompare(it.url) }.toMutableSet()
            val newApps = buildList {
                for (app in parsed.pinnedApps) {
                    if (baseApps.size + size >= MAX_PINNED_APPS) break
                    val norm = normalizeForCompare(app.url)
                    if (seenAppUrls.add(norm)) {
                        add(app.copy(id = UUID.randomUUID().toString()))
                    }
                }
            }

            val baseWidgets = if (replace) emptyList() else current.widgets
            val mergedWidgets = baseWidgets.toMutableList()
            var addedWidgets = 0
            for (widget in parsed.widgets) {
                if (mergedWidgets.size >= MAX_WIDGETS) break
                if (!isDuplicateWidget(mergedWidgets, widget)) {
                    val fresh = withFreshId(widget)
                    mergedWidgets.add(fresh)
                    addedWidgets++
                }
            }

            val next = HomeDashboardConfig(
                pinnedApps = baseApps + newApps,
                widgets = mergedWidgets,
            )
            next to DashboardImportResult(
                success = true,
                appsImported = newApps.size,
                widgetsImported = addedWidgets,
            )
        }
    }

    private fun withFreshId(widget: HomeWidget): HomeWidget {
        val freshId = UUID.randomUUID().toString()
        return when (widget) {
            is HomeWidget.SportsTeam -> widget.copy(id = freshId)
            is HomeWidget.Weather -> widget.copy(id = freshId)
            is HomeWidget.RssFeed -> widget.copy(id = freshId)
            is HomeWidget.QuickNote -> widget.copy(id = freshId)
            is HomeWidget.Countdown -> widget.copy(id = freshId)
            is HomeWidget.Checklist -> widget.copy(id = freshId)
            is HomeWidget.WorldClock -> widget.copy(id = freshId)
            is HomeWidget.BookmarkFolder -> widget.copy(id = freshId)
        }
    }

    private fun isDuplicateWidget(existing: List<HomeWidget>, candidate: HomeWidget): Boolean {
        return existing.any { item ->
            when {
                item is HomeWidget.SportsTeam && candidate is HomeWidget.SportsTeam ->
                    item.leagueId == candidate.leagueId && item.teamId == candidate.teamId
                item is HomeWidget.RssFeed && candidate is HomeWidget.RssFeed ->
                    normalizeForCompare(item.feedUrl) == normalizeForCompare(candidate.feedUrl)
                item is HomeWidget.Weather && candidate is HomeWidget.Weather ->
                    item.cityName.equals(candidate.cityName, ignoreCase = true) &&
                        item.region.equals(candidate.region, ignoreCase = true)
                item is HomeWidget.BookmarkFolder && candidate is HomeWidget.BookmarkFolder ->
                    item.folderGuid == candidate.folderGuid
                else -> false
            }
        }
    }

    private fun <R> updateAndPersist(transform: (HomeDashboardConfig) -> Pair<HomeDashboardConfig, R>): R {
        val result = synchronized(stateLock) {
            val current = _config.value
            val (next, out) = transform(current)
            if (next != current) {
                _config.value = next
                out
            } else {
                return out
            }
        }
        ioScope.launch {
            persistSync()
        }
        return result
    }

    private fun loadSync(): HomeDashboardConfig {
        return synchronized(fileLock) {
            try {
                // AtomicFile.readFully() restores from .bak automatically if the base file is missing.
                val raw = atomicFile.readFully().toString(Charsets.UTF_8)
                parseConfig(raw)
            } catch (_: FileNotFoundException) {
                HomeDashboardConfig()
            } catch (_: IOException) {
                HomeDashboardConfig()
            } catch (_: JSONException) {
                HomeDashboardConfig()
            }
        }
    }

    private fun persistSync() {
        synchronized(fileLock) {
            val bytes = serializeConfig(_config.value).toByteArray(Charsets.UTF_8)
            val stream = try {
                atomicFile.startWrite()
            } catch (_: IOException) {
                return
            }
            try {
                stream.write(bytes)
                atomicFile.finishWrite(stream)
            } catch (_: IOException) {
                atomicFile.failWrite(stream)
            }
        }
    }

    private fun parseConfig(raw: String): HomeDashboardConfig {
        val root = JSONObject(raw)
        val appsArray = root.optJSONArray(KEY_PINNED_APPS) ?: JSONArray()
        val apps = buildList {
            for (i in 0 until appsArray.length()) {
                val obj = appsArray.optJSONObject(i) ?: continue
                val id = obj.optString(KEY_ID).takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
                val url = normalizeHttpUrl(obj.optString(KEY_URL)) ?: continue
                val title = obj.optString(KEY_TITLE).trim().ifEmpty { deriveTitleFromUrl(url) }
                val accentHex = obj.optString(KEY_ACCENT_HEX).takeIf { it.isNotBlank() }
                add(PinnedApp(id = id, title = title, url = url, accentHex = accentHex))
            }
        }

        val validZoneIds = VALID_TIME_ZONE_IDS
        val widgetsArray = root.optJSONArray(KEY_WIDGETS) ?: JSONArray()
        val widgets = buildList {
            for (i in 0 until widgetsArray.length()) {
                val obj = widgetsArray.optJSONObject(i) ?: continue
                val id = obj.optString(KEY_ID).takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
                when (obj.optString(KEY_TYPE)) {
                    TYPE_SPORTS -> {
                        val leagueId = obj.optString(KEY_LEAGUE_ID)
                        val teamId = obj.optString(KEY_TEAM_ID)
                        val teamName = obj.optString(KEY_TEAM_NAME)
                        if (leagueId.isNotBlank() && teamId.isNotBlank() && teamName.isNotBlank()) {
                            add(
                                HomeWidget.SportsTeam(
                                    id = id,
                                    leagueId = leagueId,
                                    teamId = teamId,
                                    teamName = teamName,
                                    abbreviation = obj.optString(KEY_ABBREV),
                                    accentHex = obj.optString(KEY_ACCENT_HEX).takeIf { it.isNotBlank() },
                                ),
                            )
                        }
                    }

                    TYPE_WEATHER -> {
                        val cityName = obj.optString(KEY_CITY_NAME)
                        val lat = obj.optDouble(KEY_LAT, Double.NaN)
                        val lon = obj.optDouble(KEY_LON, Double.NaN)
                        if (cityName.isNotBlank() && lat.isFinite() && lon.isFinite()) {
                            add(
                                HomeWidget.Weather(
                                    id = id,
                                    cityName = cityName,
                                    region = obj.optString(KEY_REGION),
                                    latitude = lat,
                                    longitude = lon,
                                    useCelsius = obj.optBoolean(KEY_USE_CELSIUS, false),
                                ),
                            )
                        }
                    }

                    TYPE_RSS -> {
                        val feedUrl = normalizeHttpUrl(obj.optString(KEY_FEED_URL)) ?: continue
                        val siteUrl = normalizeHttpUrl(obj.optString(KEY_SITE_URL)) ?: ""
                        val title = obj.optString(KEY_TITLE).trim().ifEmpty { deriveTitleFromUrl(feedUrl) }
                        add(
                            HomeWidget.RssFeed(
                                id = id,
                                title = title,
                                feedUrl = feedUrl,
                                siteUrl = siteUrl,
                            ),
                        )
                    }

                    TYPE_NOTE -> {
                        val title = obj.optString(KEY_TITLE).trim()
                        val body = obj.optString(KEY_BODY)
                        if (title.isNotEmpty() || body.isNotBlank()) {
                            add(
                                HomeWidget.QuickNote(
                                    id = id,
                                    title = title,
                                    body = body,
                                    accentHex = obj.optString(KEY_ACCENT_HEX).takeIf { it.isNotBlank() },
                                ),
                            )
                        }
                    }

                    TYPE_COUNTDOWN -> {
                        val title = obj.optString(KEY_TITLE).trim()
                        val targetDate = obj.optString(KEY_TARGET_DATE).trim()
                        if (title.isNotEmpty() && targetDate.isNotEmpty()) {
                            add(
                                HomeWidget.Countdown(
                                    id = id,
                                    title = title,
                                    targetDate = targetDate,
                                    accentHex = obj.optString(KEY_ACCENT_HEX).takeIf { it.isNotBlank() },
                                ),
                            )
                        }
                    }

                    TYPE_CHECKLIST -> {
                        val title = obj.optString(KEY_TITLE).trim()
                        val itemsArray = obj.optJSONArray(KEY_ITEMS) ?: JSONArray()
                        val items = buildList {
                            for (j in 0 until minOf(itemsArray.length(), MAX_CHECKLIST_ITEMS)) {
                                val itemObj = itemsArray.optJSONObject(j) ?: continue
                                val text = itemObj.optString(KEY_TEXT).trim()
                                if (text.isEmpty()) continue
                                val itemId = itemObj.optString(KEY_ID).takeIf { it.isNotBlank() }
                                    ?: UUID.randomUUID().toString()
                                add(
                                    ChecklistItem(
                                        id = itemId,
                                        text = text,
                                        checked = itemObj.optBoolean(KEY_CHECKED, false),
                                    ),
                                )
                            }
                        }
                        if (title.isNotEmpty() || items.isNotEmpty()) {
                            add(
                                HomeWidget.Checklist(
                                    id = id,
                                    title = title,
                                    items = items,
                                    accentHex = obj.optString(KEY_ACCENT_HEX).takeIf { it.isNotBlank() },
                                ),
                            )
                        }
                    }

                    TYPE_WORLD_CLOCK -> {
                        val title = obj.optString(KEY_TITLE).trim()
                        val zonesArray = obj.optJSONArray(KEY_ZONES) ?: JSONArray()
                        val zones = buildList {
                            for (j in 0 until minOf(zonesArray.length(), MAX_WORLD_CLOCK_ZONES)) {
                                val zoneObj = zonesArray.optJSONObject(j) ?: continue
                                val zoneId = zoneObj.optString(KEY_ZONE_ID).trim()
                                if (zoneId.isEmpty() || zoneId !in validZoneIds) continue
                                val label = zoneObj.optString(KEY_LABEL).trim()
                                    .ifEmpty { zoneId.substringAfterLast('/').replace('_', ' ') }
                                add(WorldClockZone(zoneId = zoneId, label = label))
                            }
                        }
                        if (zones.isNotEmpty()) {
                            add(
                                HomeWidget.WorldClock(
                                    id = id,
                                    title = title,
                                    zones = zones,
                                    use24Hour = obj.optBoolean(KEY_USE_24H, false),
                                    accentHex = obj.optString(KEY_ACCENT_HEX).takeIf { it.isNotBlank() },
                                ),
                            )
                        }
                    }

                    TYPE_BOOKMARK_FOLDER -> {
                        val folderGuid = obj.optString(KEY_FOLDER_GUID).trim()
                        val title = obj.optString(KEY_TITLE).trim()
                        if (folderGuid.isNotEmpty()) {
                            add(
                                HomeWidget.BookmarkFolder(
                                    id = id,
                                    title = title,
                                    folderGuid = folderGuid,
                                    accentHex = obj.optString(KEY_ACCENT_HEX).takeIf { it.isNotBlank() },
                                ),
                            )
                        }
                    }
                }
            }
        }

        return HomeDashboardConfig(pinnedApps = apps, widgets = widgets)
    }

    private fun serializeConfig(config: HomeDashboardConfig): String {
        val root = JSONObject().put(KEY_SCHEMA_VERSION, SCHEMA_VERSION)
        val appsArray = JSONArray()
        for (app in config.pinnedApps) {
            appsArray.put(
                JSONObject()
                    .put(KEY_ID, app.id)
                    .put(KEY_TITLE, app.title)
                    .put(KEY_URL, app.url)
                    .put(KEY_ACCENT_HEX, app.accentHex ?: ""),
            )
        }
        root.put(KEY_PINNED_APPS, appsArray)

        val widgetsArray = JSONArray()
        for (widget in config.widgets) {
            val obj = JSONObject().put(KEY_ID, widget.id)
            when (widget) {
                is HomeWidget.SportsTeam -> {
                    obj.put(KEY_TYPE, TYPE_SPORTS)
                        .put(KEY_LEAGUE_ID, widget.leagueId)
                        .put(KEY_TEAM_ID, widget.teamId)
                        .put(KEY_TEAM_NAME, widget.teamName)
                        .put(KEY_ABBREV, widget.abbreviation)
                        .put(KEY_ACCENT_HEX, widget.accentHex ?: "")
                }

                is HomeWidget.Weather -> {
                    obj.put(KEY_TYPE, TYPE_WEATHER)
                        .put(KEY_CITY_NAME, widget.cityName)
                        .put(KEY_REGION, widget.region)
                        .put(KEY_LAT, widget.latitude)
                        .put(KEY_LON, widget.longitude)
                        .put(KEY_USE_CELSIUS, widget.useCelsius)
                }

                is HomeWidget.RssFeed -> {
                    obj.put(KEY_TYPE, TYPE_RSS)
                        .put(KEY_TITLE, widget.title)
                        .put(KEY_FEED_URL, widget.feedUrl)
                        .put(KEY_SITE_URL, widget.siteUrl)
                }

                is HomeWidget.QuickNote -> {
                    obj.put(KEY_TYPE, TYPE_NOTE)
                        .put(KEY_TITLE, widget.title)
                        .put(KEY_BODY, widget.body)
                        .put(KEY_ACCENT_HEX, widget.accentHex ?: "")
                }

                is HomeWidget.Countdown -> {
                    obj.put(KEY_TYPE, TYPE_COUNTDOWN)
                        .put(KEY_TITLE, widget.title)
                        .put(KEY_TARGET_DATE, widget.targetDate)
                        .put(KEY_ACCENT_HEX, widget.accentHex ?: "")
                }

                is HomeWidget.Checklist -> {
                    val itemsArray = JSONArray()
                    for (item in widget.items.take(MAX_CHECKLIST_ITEMS)) {
                        itemsArray.put(
                            JSONObject()
                                .put(KEY_ID, item.id)
                                .put(KEY_TEXT, item.text)
                                .put(KEY_CHECKED, item.checked),
                        )
                    }
                    obj.put(KEY_TYPE, TYPE_CHECKLIST)
                        .put(KEY_TITLE, widget.title)
                        .put(KEY_ITEMS, itemsArray)
                        .put(KEY_ACCENT_HEX, widget.accentHex ?: "")
                }

                is HomeWidget.WorldClock -> {
                    val zonesArray = JSONArray()
                    for (zone in widget.zones.take(MAX_WORLD_CLOCK_ZONES)) {
                        zonesArray.put(
                            JSONObject()
                                .put(KEY_ZONE_ID, zone.zoneId)
                                .put(KEY_LABEL, zone.label),
                        )
                    }
                    obj.put(KEY_TYPE, TYPE_WORLD_CLOCK)
                        .put(KEY_TITLE, widget.title)
                        .put(KEY_ZONES, zonesArray)
                        .put(KEY_USE_24H, widget.use24Hour)
                        .put(KEY_ACCENT_HEX, widget.accentHex ?: "")
                }

                is HomeWidget.BookmarkFolder -> {
                    obj.put(KEY_TYPE, TYPE_BOOKMARK_FOLDER)
                        .put(KEY_TITLE, widget.title)
                        .put(KEY_FOLDER_GUID, widget.folderGuid)
                        .put(KEY_ACCENT_HEX, widget.accentHex ?: "")
                }
            }
            widgetsArray.put(obj)
        }
        root.put(KEY_WIDGETS, widgetsArray)
        return root.toString()
    }

    companion object {
        private const val STORAGE_FILE_NAME = "fragmentedfox_home_dashboard.json"
        private const val SCHEMA_VERSION = 1
        const val MAX_PINNED_APPS = 48
        const val MAX_WIDGETS = 12
        const val MAX_CHECKLIST_ITEMS = 20
        const val MAX_WORLD_CLOCK_ZONES = 6
        const val MAX_IMPORT_BYTES = 512 * 1024

        private val VALID_TIME_ZONE_IDS: Set<String> by lazy { TimeZone.getAvailableIDs().toSet() }

        private const val KEY_SCHEMA_VERSION = "version"
        private const val KEY_PINNED_APPS = "pinnedApps"
        private const val KEY_WIDGETS = "widgets"
        private const val KEY_ID = "id"
        private const val KEY_TITLE = "title"
        private const val KEY_URL = "url"
        private const val KEY_TYPE = "type"
        private const val KEY_LEAGUE_ID = "leagueId"
        private const val KEY_TEAM_ID = "teamId"
        private const val KEY_TEAM_NAME = "teamName"
        private const val KEY_ABBREV = "abbreviation"
        private const val KEY_ACCENT_HEX = "accentHex"
        private const val KEY_CITY_NAME = "cityName"
        private const val KEY_REGION = "region"
        private const val KEY_LAT = "latitude"
        private const val KEY_LON = "longitude"
        private const val KEY_USE_CELSIUS = "useCelsius"
        private const val KEY_FEED_URL = "feedUrl"
        private const val KEY_SITE_URL = "siteUrl"
        private const val KEY_BODY = "body"
        private const val KEY_TARGET_DATE = "targetDate"
        private const val KEY_ITEMS = "items"
        private const val KEY_TEXT = "text"
        private const val KEY_CHECKED = "checked"
        private const val KEY_ZONES = "zones"
        private const val KEY_ZONE_ID = "zoneId"
        private const val KEY_LABEL = "label"
        private const val KEY_USE_24H = "use24Hour"
        private const val KEY_FOLDER_GUID = "folderGuid"

        private const val TYPE_SPORTS = "sports"
        private const val TYPE_WEATHER = "weather"
        private const val TYPE_RSS = "rss"
        private const val TYPE_NOTE = "note"
        private const val TYPE_COUNTDOWN = "countdown"
        private const val TYPE_CHECKLIST = "checklist"
        private const val TYPE_WORLD_CLOCK = "world_clock"
        private const val TYPE_BOOKMARK_FOLDER = "bookmark_folder"

        fun normalizeHttpUrl(raw: String): String? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() }) return null

            val schemeEnd = trimmed.indexOf(':')
            val slashPos = trimmed.indexOf('/')
            val hasScheme = schemeEnd > 0 && (slashPos < 0 || schemeEnd < slashPos)
            val candidate = if (hasScheme) {
                val scheme = trimmed.substring(0, schemeEnd).lowercase(Locale.ROOT)
                if (scheme != "http" && scheme != "https") return null
                trimmed
            } else {
                "https://$trimmed"
            }

            val parsed = Uri.parse(candidate)
            val host = parsed.host
            if (host.isNullOrBlank() || host.any { it.isWhitespace() || it == '\\' }) return null
            return candidate
        }

        fun normalizeForCompare(url: String): String =
            url.trim().trimEnd('/').lowercase(Locale.ROOT)

        fun deriveTitleFromUrl(url: String): String {
            val host = Uri.parse(url).host.orEmpty()
            return host.removePrefix("www.").ifEmpty { url }
        }
    }
}
