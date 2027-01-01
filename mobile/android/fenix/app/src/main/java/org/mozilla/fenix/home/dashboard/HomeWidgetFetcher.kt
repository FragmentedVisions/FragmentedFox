/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.home.dashboard

import android.net.Uri
import android.util.Xml
import androidx.core.text.HtmlCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import mozilla.components.concept.fetch.Client
import mozilla.components.concept.fetch.MutableHeaders
import mozilla.components.concept.fetch.Request
import org.json.JSONException
import org.json.JSONObject
import org.mozilla.fenix.R
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.StringReader
import java.net.URI
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

/**
 * Fetches live data for native browser-home widgets using anonymous, cookie-free requests.
 */
class HomeWidgetFetcher(private val client: Client) {
    private data class CacheEntry<T>(val value: T, val timestampMs: Long)

    private val leagueTeamsCache = ConcurrentHashMap<String, CacheEntry<List<SportsTeamCandidate>>>()
    private val scoreboardCache = ConcurrentHashMap<String, CacheEntry<String>>()
    private val sportsLiveCache = ConcurrentHashMap<String, CacheEntry<SportsTeamLiveData>>()
    private val weatherCache = ConcurrentHashMap<String, CacheEntry<WeatherLiveData>>()
    private val rssCache = ConcurrentHashMap<String, CacheEntry<RssFeedLiveData>>()

    suspend fun fetchTeamsForLeague(league: SportsLeague): List<SportsTeamCandidate> =
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            leagueTeamsCache[league.id]?.takeIf { now - it.timestampMs < SPORTS_TEAMS_TTL_MS }?.let {
                return@withContext it.value
            }

            val url = "$ESPN_API_BASE/${league.sportPath}/${league.leaguePath}/teams?limit=200"
            val body = fetchText(url, allowHttp = false) ?: return@withContext emptyList()
            val teams = parseLeagueTeams(league, body)
            if (teams.isNotEmpty()) {
                leagueTeamsCache[league.id] = CacheEntry(teams, now)
            }
            teams
        }

    suspend fun fetchSportsTeamLiveData(
        widget: HomeWidget.SportsTeam,
        forceRefresh: Boolean = false,
    ): Result<LiveFetchResult<SportsTeamLiveData>> = withContext(Dispatchers.IO) {
        val cacheKey = "${widget.leagueId}:${widget.teamId}"
        val now = System.currentTimeMillis()
        if (!forceRefresh) {
            sportsLiveCache[cacheKey]?.takeIf { now - it.timestampMs < SPORTS_LIVE_TTL_MS }?.let {
                return@withContext Result.success(LiveFetchResult(it.value, it.timestampMs))
            }
        }

        val league = SportsLeague.fromId(widget.leagueId)
            ?: return@withContext Result.failure(IllegalArgumentException("Unknown league"))

        val teamUrl = "$ESPN_API_BASE/${league.sportPath}/${league.leaguePath}/teams/${Uri.encode(widget.teamId)}"
        val teamBody = fetchText(teamUrl, allowHttp = false)
            ?: return@withContext Result.failure(IOException("Unable to reach sports data"))

        val parsed = try {
            parseTeamLiveData(league, widget, teamBody)
        } catch (e: JSONException) {
            return@withContext Result.failure(e)
        }

        val finalData = if (parsed.gameState != SportsGameState.LIVE) {
            val scoreboardBody = fetchScoreboardBody(league, forceRefresh, now)
            val scoreboardGame = scoreboardBody?.let {
                try {
                    findTeamGameInScoreboard(league, widget.teamId, it)
                } catch (_: JSONException) {
                    null
                }
            }
            when {
                scoreboardGame == null -> parsed
                scoreboardGame.gameState == SportsGameState.LIVE -> scoreboardGame.copy(
                    record = parsed.record.ifEmpty { scoreboardGame.record },
                    accentHex = parsed.accentHex ?: scoreboardGame.accentHex,
                )
                scoreboardGame.gameState == SportsGameState.FINAL && parsed.gameState == SportsGameState.IDLE ->
                    scoreboardGame.copy(
                        record = parsed.record.ifEmpty { scoreboardGame.record },
                        accentHex = parsed.accentHex ?: scoreboardGame.accentHex,
                    )
                else -> parsed
            }
        } else {
            parsed
        }

        sportsLiveCache[cacheKey] = CacheEntry(finalData, now)
        Result.success(LiveFetchResult(finalData, now))
    }

    private fun fetchScoreboardBody(league: SportsLeague, forceRefresh: Boolean, now: Long): String? {
        if (!forceRefresh) {
            scoreboardCache[league.id]?.takeIf { now - it.timestampMs < SPORTS_LIVE_TTL_MS }?.let {
                return it.value
            }
        }
        val scoreboardUrl = "$ESPN_API_BASE/${league.sportPath}/${league.leaguePath}/scoreboard?limit=500"
        val body = fetchText(scoreboardUrl, allowHttp = false) ?: return null
        scoreboardCache[league.id] = CacheEntry(body, now)
        return body
    }

    suspend fun searchCities(query: String): List<WeatherCityCandidate> =
        withContext(Dispatchers.IO) {
            val trimmed = query.trim()
            if (trimmed.length < 2) return@withContext emptyList()
            val lang = Locale.getDefault().language.ifBlank { "en" }
            val url = "$OPEN_METEO_GEOCODING_URL?name=${Uri.encode(trimmed)}&count=8&language=${Uri.encode(lang)}&format=json"
            val body = fetchText(url, allowHttp = false) ?: return@withContext emptyList()
            parseCityResults(body)
        }

    suspend fun fetchWeatherLiveData(
        widget: HomeWidget.Weather,
        forceRefresh: Boolean = false,
    ): Result<LiveFetchResult<WeatherLiveData>> = withContext(Dispatchers.IO) {
        val cacheKey = "${widget.latitude},${widget.longitude}:${widget.useCelsius}"
        val now = System.currentTimeMillis()
        if (!forceRefresh) {
            weatherCache[cacheKey]?.takeIf { now - it.timestampMs < WEATHER_TTL_MS }?.let {
                return@withContext Result.success(LiveFetchResult(it.value, it.timestampMs))
            }
        }

        val tempUnit = if (widget.useCelsius) "celsius" else "fahrenheit"
        val windUnit = if (widget.useCelsius) "kmh" else "mph"
        val url = "$OPEN_METEO_FORECAST_URL" +
            "?latitude=${widget.latitude}&longitude=${widget.longitude}" +
            "&current=temperature_2m,apparent_temperature,weather_code,wind_speed_10m,is_day" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min" +
            "&temperature_unit=$tempUnit&wind_speed_unit=$windUnit&timezone=auto&forecast_days=4"

        val body = fetchText(url, allowHttp = false)
            ?: return@withContext Result.failure(IOException("Unable to reach weather service"))

        val liveData = try {
            parseWeatherLiveData(body, widget.useCelsius)
        } catch (e: JSONException) {
            return@withContext Result.failure(e)
        }

        weatherCache[cacheKey] = CacheEntry(liveData, now)
        Result.success(LiveFetchResult(liveData, now))
    }

    suspend fun resolveFeedInfo(rawUrl: String): Result<Pair<String, String>> =
        withContext(Dispatchers.IO) {
            val normalized = HomeDashboardStorage.normalizeHttpUrl(rawUrl)
                ?: return@withContext Result.failure(IllegalArgumentException("Invalid URL"))
            val (feedUrl, feedData) = discoverAndFetchFeed(normalized)
                ?: return@withContext Result.failure(IOException("No valid RSS or Atom feed found"))
            val title = feedData.feedTitle.ifBlank { HomeDashboardStorage.deriveTitleFromUrl(feedUrl) }
            rssCache[feedUrl] = CacheEntry(feedData, System.currentTimeMillis())
            Result.success(feedUrl to title)
        }

    suspend fun fetchRssFeedLiveData(
        widget: HomeWidget.RssFeed,
        forceRefresh: Boolean = false,
    ): Result<LiveFetchResult<RssFeedLiveData>> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (!forceRefresh) {
            rssCache[widget.feedUrl]?.takeIf { now - it.timestampMs < RSS_TTL_MS }?.let {
                val cached = if (widget.title.isNotBlank()) it.value.copy(feedTitle = widget.title) else it.value
                return@withContext Result.success(LiveFetchResult(cached, it.timestampMs))
            }
        }

        val (_, feedData) = discoverAndFetchFeed(widget.feedUrl)
            ?: return@withContext Result.failure(IOException("Unable to load feed"))

        val resolvedSite = feedData.siteUrl.takeIf { it.isNotBlank() && it != widget.feedUrl }
            ?: widget.siteUrl.takeIf { it.isNotBlank() }
            ?: feedData.siteUrl
        val merged = feedData.copy(
            feedTitle = widget.title.ifBlank { feedData.feedTitle },
            siteUrl = resolvedSite,
        )
        rssCache[widget.feedUrl] = CacheEntry(merged, now)
        Result.success(LiveFetchResult(merged, now))
    }

    private fun discoverAndFetchFeed(initialUrl: String): Pair<String, RssFeedLiveData>? {
        val initialBody = fetchText(initialUrl, allowHttp = true) ?: return null
        val directParsed = parseFeedXml(initialBody, baseUrl = initialUrl, fallbackSiteUrl = initialUrl)
        if (directParsed != null && directParsed.articles.isNotEmpty()) {
            return initialUrl to directParsed
        }

        val lower = initialBody.lowercase(Locale.ROOT)
        val looksLikeHtml = lower.contains("<html") || lower.contains("<!doctype html")
        if (looksLikeHtml) {
            val discoveredUrl = findAlternateFeedUrl(initialUrl, initialBody) ?: return null
            val feedBody = fetchText(discoveredUrl, allowHttp = true) ?: return null
            val parsed = parseFeedXml(feedBody, baseUrl = discoveredUrl, fallbackSiteUrl = initialUrl) ?: return null
            return discoveredUrl to parsed
        }

        return directParsed?.let { initialUrl to it }
    }

    private fun fetchText(url: String, allowHttp: Boolean): String? {
        val scheme = Uri.parse(url).scheme?.lowercase(Locale.ROOT) ?: return null
        if (scheme != "https" && !(allowHttp && scheme == "http")) {
            return null
        }

        val request = Request(
            url = url,
            headers = MutableHeaders(
                "Accept" to "application/json, application/rss+xml, application/atom+xml, application/xml, text/xml, text/html;q=0.8",
            ),
            connectTimeout = TIMEOUT_SECONDS to TimeUnit.SECONDS,
            readTimeout = TIMEOUT_SECONDS to TimeUnit.SECONDS,
            cookiePolicy = Request.CookiePolicy.OMIT,
            useCaches = false,
            private = true,
        )

        return try {
            client.fetch(request).use { response ->
                if (response.status !in HTTP_OK..HTTP_OK_MAX) {
                    return null
                }
                response.body.useStream { stream ->
                    val output = ByteArrayOutputStream()
                    val buffer = ByteArray(BUFFER_SIZE)
                    var total = 0
                    while (true) {
                        val read = stream.read(buffer)
                        if (read <= 0) break
                        total += read
                        if (total > MAX_RESPONSE_BYTES) {
                            return@useStream null
                        }
                        output.write(buffer, 0, read)
                    }
                    output.toString(Charsets.UTF_8.name())
                }
            }
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private fun parseLeagueTeams(league: SportsLeague, body: String): List<SportsTeamCandidate> {
        return try {
            val root = JSONObject(body)
            val sports = root.optJSONArray("sports") ?: return emptyList()
            val leagues = sports.optJSONObject(0)?.optJSONArray("leagues") ?: return emptyList()
            val teamsArray = leagues.optJSONObject(0)?.optJSONArray("teams") ?: return emptyList()

            buildList {
                for (i in 0 until teamsArray.length()) {
                    val teamObj = teamsArray.optJSONObject(i)?.optJSONObject("team") ?: continue
                    val id = teamObj.optString("id")
                    val displayName = teamObj.optString("displayName")
                    val abbrev = teamObj.optString("abbreviation")
                    val color = teamObj.optString("color").takeIf { it.isNotBlank() }
                    if (id.isNotBlank() && displayName.isNotBlank()) {
                        add(
                            SportsTeamCandidate(
                                league = league,
                                teamId = id,
                                displayName = displayName,
                                abbreviation = abbrev,
                                accentHex = color,
                            ),
                        )
                    }
                }
            }.sortedBy { it.displayName }
        } catch (_: JSONException) {
            emptyList()
        }
    }

    private fun parseTeamLiveData(
        league: SportsLeague,
        widget: HomeWidget.SportsTeam,
        body: String,
    ): SportsTeamLiveData {
        val root = JSONObject(body)
        val team = root.optJSONObject("team") ?: JSONObject()
        val teamName = team.optString("displayName").ifBlank { widget.teamName }
        val abbrev = team.optString("abbreviation").ifBlank { widget.abbreviation }
        val accentHex = team.optString("color").takeIf { it.isNotBlank() } ?: widget.accentHex
        val record = team.optJSONObject("record")
            ?.optJSONArray("items")
            ?.optJSONObject(0)
            ?.optString("summary")
            .orEmpty()

        val teamPageUrl = safeHttpsUrl(
            team.optJSONArray("links")?.optJSONObject(0)?.optString("href"),
        ) ?: league.webUrl

        val nextEvent = team.optJSONArray("nextEvent")?.optJSONObject(0)
        if (nextEvent == null) {
            return SportsTeamLiveData(
                teamName = teamName,
                abbreviation = abbrev,
                record = record,
                accentHex = accentHex,
                gameState = SportsGameState.IDLE,
                statusText = "",
                opponentName = "",
                opponentAbbrev = "",
                teamScore = null,
                opponentScore = null,
                isHome = true,
                gameUrl = teamPageUrl,
            )
        }

        return parseEventForTeam(
            event = nextEvent,
            teamId = widget.teamId,
            fallbackTeamName = teamName,
            fallbackAbbrev = abbrev,
            record = record,
            accentHex = accentHex,
            fallbackUrl = teamPageUrl,
        )
    }

    private fun findTeamGameInScoreboard(
        league: SportsLeague,
        teamId: String,
        body: String,
    ): SportsTeamLiveData? {
        val root = JSONObject(body)
        val events = root.optJSONArray("events") ?: return null
        var best: SportsTeamLiveData? = null

        for (i in 0 until events.length()) {
            val event = events.optJSONObject(i) ?: continue
            val competitors = event.optJSONArray("competitions")
                ?.optJSONObject(0)
                ?.optJSONArray("competitors")
                ?: continue
            var matches = false
            for (j in 0 until competitors.length()) {
                val comp = competitors.optJSONObject(j) ?: continue
                val id = comp.optString("id").takeIf { it.isNotBlank() }
                    ?: comp.optJSONObject("team")?.optString("id")
                if (id == teamId) {
                    matches = true
                    break
                }
            }
            if (!matches) continue

            val candidate = parseEventForTeam(
                event = event,
                teamId = teamId,
                fallbackTeamName = "",
                fallbackAbbrev = "",
                record = "",
                accentHex = null,
                fallbackUrl = league.webUrl,
            )
            if (candidate.gameState == SportsGameState.LIVE) {
                return candidate
            }
            if (best == null || candidate.gameState == SportsGameState.FINAL) {
                best = candidate
            }
        }
        return best
    }

    private fun parseEventForTeam(
        event: JSONObject,
        teamId: String,
        fallbackTeamName: String,
        fallbackAbbrev: String,
        record: String,
        accentHex: String?,
        fallbackUrl: String,
    ): SportsTeamLiveData {
        val competition = event.optJSONArray("competitions")?.optJSONObject(0)
        val statusObj = competition?.optJSONObject("status") ?: event.optJSONObject("status")
        val statusType = statusObj?.optJSONObject("type")
        val stateRaw = statusType?.optString("state").orEmpty()
        val gameState = when (stateRaw) {
            "in" -> SportsGameState.LIVE
            "pre" -> SportsGameState.UPCOMING
            "post" -> SportsGameState.FINAL
            else -> SportsGameState.IDLE
        }
        val statusText = statusType?.optString("shortDetail")
            ?.takeIf { it.isNotBlank() }
            ?: statusType?.optString("description").orEmpty()

        val competitors = competition?.optJSONArray("competitors")
        var teamComp: JSONObject? = null
        var oppComp: JSONObject? = null
        if (competitors != null) {
            for (i in 0 until competitors.length()) {
                val comp = competitors.optJSONObject(i) ?: continue
                val id = comp.optString("id").takeIf { it.isNotBlank() }
                    ?: comp.optJSONObject("team")?.optString("id")
                if (id == teamId) {
                    teamComp = comp
                } else {
                    oppComp = comp
                }
            }
        }

        val teamInfo = teamComp?.optJSONObject("team")
        val oppInfo = oppComp?.optJSONObject("team")
        val teamName = teamInfo?.optString("displayName")?.takeIf { it.isNotBlank() } ?: fallbackTeamName
        val teamAbbrev = teamInfo?.optString("abbreviation")?.takeIf { it.isNotBlank() } ?: fallbackAbbrev
        val resolvedAccent = accentHex ?: teamInfo?.optString("color")?.takeIf { it.isNotBlank() }
        val oppName = oppInfo?.optString("shortDisplayName")?.takeIf { it.isNotBlank() }
            ?: oppInfo?.optString("displayName").orEmpty()
        val oppAbbrev = oppInfo?.optString("abbreviation").orEmpty()
        val isHome = teamComp?.optString("homeAway") == "home"
        val showScores = gameState == SportsGameState.LIVE || gameState == SportsGameState.FINAL
        val teamScore = if (showScores) parseEspnScore(teamComp) else null
        val opponentScore = if (showScores) parseEspnScore(oppComp) else null

        val gameUrl = safeHttpsUrl(
            event.optJSONArray("links")?.optJSONObject(0)?.optString("href"),
        ) ?: fallbackUrl

        return SportsTeamLiveData(
            teamName = teamName,
            abbreviation = teamAbbrev,
            record = record,
            accentHex = resolvedAccent,
            gameState = gameState,
            statusText = statusText,
            opponentName = oppName,
            opponentAbbrev = oppAbbrev,
            teamScore = teamScore,
            opponentScore = opponentScore,
            isHome = isHome,
            gameUrl = gameUrl,
        )
    }

    private fun parseEspnScore(competitor: JSONObject?): String? {
        if (competitor == null) return null
        val scoreAny = competitor.opt("score") ?: return null
        return when (scoreAny) {
            is JSONObject -> scoreAny.optString("displayValue").takeIf { it.isNotBlank() }
            is String -> scoreAny.takeIf { it.isNotBlank() }
            is Number -> scoreAny.toString()
            else -> null
        }
    }

    private fun parseCityResults(body: String): List<WeatherCityCandidate> {
        return try {
            val root = JSONObject(body)
            val results = root.optJSONArray("results") ?: return emptyList()
            buildList {
                for (i in 0 until results.length()) {
                    val item = results.optJSONObject(i) ?: continue
                    val name = item.optString("name")
                    val lat = item.optDouble("latitude", Double.NaN)
                    val lon = item.optDouble("longitude", Double.NaN)
                    if (name.isNotBlank() && lat.isFinite() && lon.isFinite()) {
                        add(
                            WeatherCityCandidate(
                                name = name,
                                region = item.optString("admin1"),
                                country = item.optString("country"),
                                latitude = lat,
                                longitude = lon,
                            ),
                        )
                    }
                }
            }
        } catch (_: JSONException) {
            emptyList()
        }
    }

    private fun parseWeatherLiveData(body: String, useCelsius: Boolean): WeatherLiveData {
        val root = JSONObject(body)
        val current = root.getJSONObject("current")
        val daily = root.getJSONObject("daily")
        val times = daily.getJSONArray("time")
        val codes = daily.getJSONArray("weather_code")
        val maxes = daily.getJSONArray("temperature_2m_max")
        val mins = daily.getJSONArray("temperature_2m_min")

        val highToday = if (maxes.length() > 0) maxes.optDouble(0, 0.0).roundToInt() else 0
        val lowToday = if (mins.length() > 0) mins.optDouble(0, 0.0).roundToInt() else 0

        val forecast = buildList {
            for (i in 1 until minOf(times.length(), 4)) {
                add(
                    WeatherDayForecast(
                        dayLabel = formatDayLabel(times.optString(i)),
                        weatherCode = codes.optInt(i, -1),
                        maxTemp = maxes.optDouble(i, 0.0).roundToInt(),
                        minTemp = mins.optDouble(i, 0.0).roundToInt(),
                    ),
                )
            }
        }

        return WeatherLiveData(
            temperature = current.optDouble("temperature_2m", 0.0).roundToInt(),
            feelsLike = current.optDouble("apparent_temperature", 0.0).roundToInt(),
            weatherCode = current.optInt("weather_code", -1),
            isDay = current.optInt("is_day", 1) == 1,
            windSpeed = current.optDouble("wind_speed_10m", 0.0).roundToInt(),
            highTemp = highToday,
            lowTemp = lowToday,
            useCelsius = useCelsius,
            forecast = forecast,
        )
    }

    private fun findAlternateFeedUrl(baseUrl: String, html: String): String? {
        val linkRegex = Regex("""<link\b[^>]*>""", RegexOption.IGNORE_CASE)
        val typeRegex = Regex("""type\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
        val relRegex = Regex("""rel\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
        val hrefRegex = Regex("""href\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)

        for (match in linkRegex.findAll(html)) {
            val tag = match.value
            val rel = relRegex.find(tag)?.groupValues?.getOrNull(1)?.lowercase(Locale.ROOT) ?: continue
            if (!rel.contains("alternate")) continue
            val type = typeRegex.find(tag)?.groupValues?.getOrNull(1)?.lowercase(Locale.ROOT) ?: continue
            if (!type.contains("rss") && !type.contains("atom")) continue
            val href = hrefRegex.find(tag)?.groupValues?.getOrNull(1) ?: continue
            val resolved = try {
                URI(baseUrl).resolve(href).toString()
            } catch (_: IllegalArgumentException) {
                null
            }
            val normalized = resolved?.let { HomeDashboardStorage.normalizeHttpUrl(it) }
            if (normalized != null) {
                return normalized
            }
        }
        return null
    }

    private fun parseFeedXml(xmlText: String, baseUrl: String, fallbackSiteUrl: String): RssFeedLiveData? {
        return try {
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            parser.setInput(StringReader(xmlText))

            var isAtom = false
            var inItem = false
            var feedTitle = ""
            var feedTitleDone = false
            var siteUrl = fallbackSiteUrl
            var itemTitle = ""
            var itemLink = ""
            var itemDate = ""
            val tagStack = ArrayDeque<String>()
            val articles = mutableListOf<RssArticle>()

            var eventType = parser.eventType
            while (eventType != XmlPullParser.END_DOCUMENT) {
                when (eventType) {
                    XmlPullParser.START_TAG -> {
                        val name = parser.name.orEmpty().lowercase(Locale.ROOT)
                        tagStack.addLast(name)
                        when (name) {
                            "feed" -> isAtom = true
                            "item", "entry" -> {
                                inItem = true
                                itemTitle = ""
                                itemLink = ""
                                itemDate = ""
                            }

                            "link" -> if (isAtom) {
                                val parent = tagStack.getOrNull(tagStack.lastIndex - 1)
                                val isDirectItemChild = inItem && parent == "entry"
                                val isDirectFeedChild = !inItem && parent == "feed"
                                if (isDirectItemChild || isDirectFeedChild) {
                                    val rel = parser.getAttributeValue(null, "rel")?.lowercase(Locale.ROOT)
                                    val href = parser.getAttributeValue(null, "href").orEmpty().trim()
                                    val resolvedHref = resolveUrl(baseUrl, href)
                                    val normalized = resolvedHref?.let { HomeDashboardStorage.normalizeHttpUrl(it) }
                                    if (normalized != null && (rel == null || rel == "alternate")) {
                                        if (isDirectItemChild && itemLink.isEmpty()) {
                                            itemLink = normalized
                                        } else if (isDirectFeedChild && siteUrl == fallbackSiteUrl) {
                                            siteUrl = normalized
                                        }
                                    }
                                }
                            }
                        }
                    }

                    XmlPullParser.TEXT -> {
                        val text = parser.text.orEmpty()
                        if (text.isNotBlank() && tagStack.isNotEmpty()) {
                            val currentTag = tagStack.last()
                            val parentTag = tagStack.getOrNull(tagStack.lastIndex - 1)
                            if (inItem) {
                                val isDirectItemChild = parentTag == "item" || parentTag == "entry"
                                if (isDirectItemChild) {
                                    when (currentTag) {
                                        "title" -> itemTitle += text
                                        "link" -> if (!isAtom) itemLink += text
                                        "pubdate", "published", "updated", "dc:date" ->
                                            if (itemDate.isEmpty()) itemDate = text
                                    }
                                }
                            } else {
                                val isDirectChannelChild = parentTag == "channel" || parentTag == "feed"
                                if (isDirectChannelChild) {
                                    when (currentTag) {
                                        "title" -> if (!feedTitleDone) feedTitle += text
                                        "link" -> if (!isAtom) {
                                            val resolved = resolveUrl(baseUrl, text.trim())
                                            resolved?.let { HomeDashboardStorage.normalizeHttpUrl(it) }?.let {
                                                if (siteUrl == fallbackSiteUrl) {
                                                    siteUrl = it
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    XmlPullParser.END_TAG -> {
                        val name = parser.name.orEmpty().lowercase(Locale.ROOT)
                        val parentTag = tagStack.getOrNull(tagStack.lastIndex - 1)
                        if (!inItem && name == "title" &&
                            (parentTag == "channel" || parentTag == "feed") &&
                            feedTitle.isNotBlank()
                        ) {
                            feedTitleDone = true
                        }
                        if (name == "item" || name == "entry") {
                            val cleanTitle = cleanHtmlText(itemTitle)
                            val resolvedItemLink = resolveUrl(baseUrl, itemLink.trim())
                            val normalizedLink = resolvedItemLink?.let { HomeDashboardStorage.normalizeHttpUrl(it) }
                            if (cleanTitle.isNotEmpty() && normalizedLink != null && articles.size < MAX_RSS_ARTICLES) {
                                articles.add(
                                    RssArticle(
                                        title = cleanTitle,
                                        link = normalizedLink,
                                        publishedLabel = formatFeedDate(itemDate),
                                    ),
                                )
                            }
                            inItem = false
                        }
                        if (tagStack.isNotEmpty()) {
                            tagStack.removeLast()
                        }
                    }
                }
                eventType = parser.next()
            }

            if (feedTitle.isEmpty() && articles.isEmpty()) {
                return null
            }

            RssFeedLiveData(
                feedTitle = cleanHtmlText(feedTitle),
                articles = articles,
                siteUrl = siteUrl,
            )
        } catch (_: XmlPullParserException) {
            null
        } catch (_: IOException) {
            null
        }
    }

    private fun resolveUrl(baseUrl: String, candidate: String): String? {
        if (candidate.isBlank()) return null
        return runCatching { URI(baseUrl).resolve(candidate).toString() }.getOrNull() ?: candidate
    }

    private fun cleanHtmlText(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        return HtmlCompat.fromHtml(trimmed, HtmlCompat.FROM_HTML_MODE_LEGACY).toString().trim()
    }

    private fun safeHttpsUrl(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val normalized = HomeDashboardStorage.normalizeHttpUrl(raw) ?: return null
        return if (normalized.startsWith("https://", ignoreCase = true)) normalized else null
    }

    private fun formatDayLabel(isoDate: String): String {
        return try {
            val input = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val date = input.parse(isoDate) ?: return isoDate
            SimpleDateFormat("EEE", Locale.getDefault()).format(date)
        } catch (_: ParseException) {
            isoDate
        }
    }

    private fun formatFeedDate(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val sanitized = trimmed.replace(FRACTIONAL_SECONDS_REGEX, "")
        val patterns = listOf(
            "EEE, dd MMM yyyy HH:mm:ss Z",
            "EEE, dd MMM yyyy HH:mm:ss zzz",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd",
        )
        var parsed: Date? = null
        for (pattern in patterns) {
            try {
                val fmt = SimpleDateFormat(pattern, Locale.US)
                if (pattern.endsWith("'Z'")) {
                    fmt.timeZone = TimeZone.getTimeZone("UTC")
                }
                parsed = fmt.parse(sanitized)
                if (parsed != null) break
            } catch (_: ParseException) {
                // Try next format
            }
        }
        val date = parsed ?: return ""
        val now = System.currentTimeMillis()
        val diffMs = now - date.time
        return if (diffMs in 0..WEEK_MS) {
            android.text.format.DateUtils.getRelativeTimeSpanString(
                date.time,
                now,
                MINUTE_MS,
                android.text.format.DateUtils.FORMAT_ABBREV_RELATIVE,
            ).toString()
        } else {
            SimpleDateFormat("MMM d", Locale.getDefault()).format(date)
        }
    }

    companion object {
        private const val ESPN_API_BASE = "https://site.api.espn.com/apis/site/v2/sports"
        private const val OPEN_METEO_GEOCODING_URL = "https://geocoding-api.open-meteo.com/v1/search"
        private const val OPEN_METEO_FORECAST_URL = "https://api.open-meteo.com/v1/forecast"

        private const val HTTP_OK = 200
        private const val HTTP_OK_MAX = 299
        private const val TIMEOUT_SECONDS = 10L
        private const val BUFFER_SIZE = 8192
        private const val MAX_RESPONSE_BYTES = 2 * 1024 * 1024
        private const val MAX_RSS_ARTICLES = 4
        private const val MINUTE_MS = 60_000L
        private const val WEEK_MS = 7L * 24L * 60L * 60L * 1000L

        private val FRACTIONAL_SECONDS_REGEX = Regex("""\.\d+(?=(Z|[+-]\d\d:?\d\d|$))""")

        private const val SPORTS_TEAMS_TTL_MS = 24 * 60 * 60 * 1000L
        private const val SPORTS_LIVE_TTL_MS = 60 * 1000L
        private const val WEATHER_TTL_MS = 10 * 60 * 1000L
        private const val RSS_TTL_MS = 10 * 60 * 1000L

        fun weatherCodeLabelRes(code: Int): Int = when (code) {
            0 -> R.string.home_dashboard_weather_clear
            1, 2 -> R.string.home_dashboard_weather_partly_cloudy
            3 -> R.string.home_dashboard_weather_cloudy
            45, 48 -> R.string.home_dashboard_weather_fog
            51, 53, 55, 56, 57 -> R.string.home_dashboard_weather_drizzle
            61, 63, 65, 66, 67 -> R.string.home_dashboard_weather_rain
            71, 73, 75, 77, 85, 86 -> R.string.home_dashboard_weather_snow
            80, 81, 82 -> R.string.home_dashboard_weather_showers
            95, 96, 99 -> R.string.home_dashboard_weather_thunderstorm
            else -> R.string.home_dashboard_weather_unknown
        }
    }
}
