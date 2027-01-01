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
import java.io.IOException
import java.util.Locale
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

    fun pinApp(title: String, url: String, accentHex: String? = null): Boolean {
        val normalizedUrl = normalizeHttpUrl(url) ?: return false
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
                current.copy(pinnedApps = updated) to true
            } else if (current.pinnedApps.size >= MAX_PINNED_APPS) {
                current to false
            } else {
                val app = PinnedApp(
                    id = UUID.randomUUID().toString(),
                    title = resolvedTitle,
                    url = normalizedUrl,
                    accentHex = cleanAccent,
                )
                current.copy(pinnedApps = current.pinnedApps + app) to true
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

    fun updateApp(id: String, title: String, url: String, accentHex: String? = null): Boolean {
        val normalizedUrl = normalizeHttpUrl(url) ?: return false
        val resolvedTitle = title.trim().ifEmpty { deriveTitleFromUrl(normalizedUrl) }
        val cleanAccent = accentHex?.trim()?.takeIf { it.isNotEmpty() }
        return updateAndPersist { current ->
            val index = current.pinnedApps.indexOfFirst { it.id == id }
            if (index < 0) {
                current to false
            } else {
                val updated = current.pinnedApps.toMutableList()
                updated[index] = updated[index].copy(
                    title = resolvedTitle,
                    url = normalizedUrl,
                    accentHex = cleanAccent,
                )
                current.copy(pinnedApps = updated) to true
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

    fun addWidget(widget: HomeWidget): Boolean {
        return updateAndPersist { current ->
            if (current.widgets.size >= MAX_WIDGETS) {
                current to false
            } else if (isDuplicateWidget(current.widgets, widget)) {
                current to true
            } else {
                current.copy(widgets = current.widgets + widget) to true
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
            if (!atomicFile.baseFile.exists()) {
                return@synchronized HomeDashboardConfig()
            }
            try {
                val raw = atomicFile.readFully().toString(Charsets.UTF_8)
                parseConfig(raw)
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
                }
            }
        }

        return HomeDashboardConfig(pinnedApps = apps, widgets = widgets)
    }

    private fun serializeConfig(config: HomeDashboardConfig): String {
        val root = JSONObject()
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
            }
            widgetsArray.put(obj)
        }
        root.put(KEY_WIDGETS, widgetsArray)
        return root.toString()
    }

    companion object {
        private const val STORAGE_FILE_NAME = "fragmentedfox_home_dashboard.json"
        private const val MAX_PINNED_APPS = 48
        private const val MAX_WIDGETS = 12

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

        private const val TYPE_SPORTS = "sports"
        private const val TYPE_WEATHER = "weather"
        private const val TYPE_RSS = "rss"
        private const val TYPE_NOTE = "note"
        private const val TYPE_COUNTDOWN = "countdown"

        fun normalizeHttpUrl(raw: String): String? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return null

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
            if (host.isNullOrBlank()) return null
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
