/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.home.dashboard

/**
 * A website or bookmark pinned to the FragmentedFox browser home screen grid.
 */
data class PinnedApp(
    val id: String,
    val title: String,
    val url: String,
    val accentHex: String? = null,
)

/**
 * Sports leagues supported by the native Sports Team widget via ESPN's public site API.
 */
enum class SportsLeague(
    val id: String,
    val label: String,
    val sportPath: String,
    val leaguePath: String,
    val webUrl: String,
) {
    NBA("nba", "NBA", "basketball", "nba", "https://www.espn.com/nba/"),
    NFL("nfl", "NFL", "football", "nfl", "https://www.espn.com/nfl/"),
    MLB("mlb", "MLB", "baseball", "mlb", "https://www.espn.com/mlb/"),
    NHL("nhl", "NHL", "hockey", "nhl", "https://www.espn.com/nhl/"),
    WNBA("wnba", "WNBA", "basketball", "wnba", "https://www.espn.com/wnba/"),
    MLS("mls", "MLS", "soccer", "usa.1", "https://www.espn.com/soccer/"),
    NCAAM("ncaam", "NCAA M", "basketball", "mens-college-basketball", "https://www.espn.com/mens-college-basketball/"),
    NCAAF("ncaaf", "NCAA F", "football", "college-football", "https://www.espn.com/college-football/"),
    EPL("epl", "EPL", "soccer", "eng.1", "https://www.espn.com/soccer/"),
    UCL("ucl", "UCL", "soccer", "uefa.champions", "https://www.espn.com/soccer/"),
    LALIGA("laliga", "La Liga", "soccer", "esp.1", "https://www.espn.com/soccer/"),
    ;

    companion object {
        fun fromId(id: String): SportsLeague? = entries.firstOrNull { it.id == id }
    }
}

/**
 * A native widget card configured by the user on the browser home screen.
 */
sealed class HomeWidget {
    abstract val id: String

    data class SportsTeam(
        override val id: String,
        val leagueId: String,
        val teamId: String,
        val teamName: String,
        val abbreviation: String,
        val accentHex: String? = null,
    ) : HomeWidget()

    data class Weather(
        override val id: String,
        val cityName: String,
        val region: String = "",
        val latitude: Double,
        val longitude: Double,
        val useCelsius: Boolean = false,
    ) : HomeWidget()

    data class RssFeed(
        override val id: String,
        val title: String,
        val feedUrl: String,
        val siteUrl: String = "",
    ) : HomeWidget()

    data class QuickNote(
        override val id: String,
        val title: String,
        val body: String,
        val accentHex: String? = null,
    ) : HomeWidget()

    data class Countdown(
        override val id: String,
        val title: String,
        val targetDate: String,
        val accentHex: String? = null,
    ) : HomeWidget()

    data class Checklist(
        override val id: String,
        val title: String,
        val items: List<ChecklistItem> = emptyList(),
        val accentHex: String? = null,
    ) : HomeWidget()

    data class WorldClock(
        override val id: String,
        val title: String,
        val zones: List<WorldClockZone> = emptyList(),
        val use24Hour: Boolean = false,
        val accentHex: String? = null,
    ) : HomeWidget()

    data class BookmarkFolder(
        override val id: String,
        val title: String,
        val folderGuid: String,
        val accentHex: String? = null,
    ) : HomeWidget()
}

data class ChecklistItem(
    val id: String,
    val text: String,
    val checked: Boolean = false,
)

data class WorldClockZone(
    val zoneId: String,
    val label: String,
)

data class BookmarkFolderCandidate(
    val guid: String,
    val title: String,
    val itemCount: Int,
)

enum class AppSaveResult {
    SAVED,
    INVALID_URL,
    DUPLICATE,
    LIMIT_REACHED,
}

enum class WidgetAddResult {
    ADDED,
    DUPLICATE,
    LIMIT_REACHED,
}

data class DashboardImportResult(
    val success: Boolean,
    val appsImported: Int = 0,
    val widgetsImported: Int = 0,
)

data class LiveFetchResult<T>(
    val data: T,
    val fetchedAtMs: Long,
)

/**
 * Persisted configuration for the FragmentedFox browser home screen.
 */
data class HomeDashboardConfig(
    val pinnedApps: List<PinnedApp> = emptyList(),
    val widgets: List<HomeWidget> = emptyList(),
)

/**
 * Loading state wrapper for live widget data.
 */
sealed class WidgetLoadState<out T> {
    data object Loading : WidgetLoadState<Nothing>()
    data class Ready<T>(val data: T, val updatedAtMillis: Long) : WidgetLoadState<T>()
    data class Error(val message: String) : WidgetLoadState<Nothing>()
}

enum class SportsGameState {
    LIVE,
    UPCOMING,
    FINAL,
    IDLE,
}

data class SportsTeamLiveData(
    val teamName: String,
    val abbreviation: String,
    val record: String,
    val accentHex: String?,
    val gameState: SportsGameState,
    val statusText: String,
    val opponentName: String,
    val opponentAbbrev: String,
    val teamScore: String?,
    val opponentScore: String?,
    val isHome: Boolean,
    val gameUrl: String,
)

data class WeatherDayForecast(
    val dayLabel: String,
    val weatherCode: Int,
    val maxTemp: Int,
    val minTemp: Int,
)

data class WeatherLiveData(
    val temperature: Int,
    val feelsLike: Int,
    val weatherCode: Int,
    val isDay: Boolean,
    val windSpeed: Int,
    val highTemp: Int,
    val lowTemp: Int,
    val useCelsius: Boolean,
    val forecast: List<WeatherDayForecast>,
)

data class RssArticle(
    val title: String,
    val link: String,
    val publishedLabel: String,
)

data class RssFeedLiveData(
    val feedTitle: String,
    val articles: List<RssArticle>,
    val siteUrl: String,
)

data class SportsTeamCandidate(
    val league: SportsLeague,
    val teamId: String,
    val displayName: String,
    val abbreviation: String,
    val accentHex: String?,
)

data class WeatherCityCandidate(
    val name: String,
    val region: String,
    val country: String,
    val latitude: Double,
    val longitude: Double,
)

data class BookmarkCandidate(
    val title: String,
    val url: String,
)
