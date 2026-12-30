/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.home.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mozilla.appservices.places.BookmarkRoot
import mozilla.components.concept.storage.BookmarkNode
import mozilla.components.concept.storage.BookmarkNodeType
import mozilla.components.concept.storage.BookmarksStorage
import org.mozilla.fenix.R
import org.mozilla.fenix.compose.Favicon
import org.mozilla.fenix.theme.FirefoxTheme
import java.util.UUID
import mozilla.components.ui.icons.R as iconsR

internal enum class AddWidgetTab {
    SPORTS,
    WEATHER,
    RSS,
}

@Composable
internal fun AddOrEditPinnedAppDialog(
    editingApp: PinnedApp?,
    bookmarksStorage: BookmarksStorage,
    onDismiss: () -> Unit,
    onSaveManual: (title: String, url: String) -> Boolean,
    onSelectBookmark: (title: String, url: String) -> Unit,
) {
    var mode by remember { mutableStateOf(0) }
    var title by remember(editingApp) { mutableStateOf(editingApp?.title.orEmpty()) }
    var url by remember(editingApp) { mutableStateOf(editingApp?.url.orEmpty()) }
    var urlError by remember { mutableStateOf<String?>(null) }

    var bookmarks by remember { mutableStateOf<List<BookmarkCandidate>>(emptyList()) }
    var bookmarksLoaded by remember { mutableStateOf(false) }
    var bookmarkFilter by remember { mutableStateOf("") }

    val invalidUrlMsg = stringResource(R.string.home_dashboard_invalid_url)

    LaunchedEffect(mode, editingApp) {
        if (editingApp == null && mode == 1 && !bookmarksLoaded) {
            val loaded = withContext(Dispatchers.IO) {
                val root = bookmarksStorage.getTree(BookmarkRoot.Root.id, recursive = true).getOrNull()
                collectBookmarks(root)
            }
            bookmarks = loaded
            bookmarksLoaded = true
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (editingApp != null) {
                    stringResource(R.string.home_dashboard_edit_app_title)
                } else {
                    stringResource(R.string.home_dashboard_add_app_title)
                },
                style = FirefoxTheme.typography.headline6,
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (editingApp == null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        DashboardPill(
                            label = stringResource(R.string.home_dashboard_tab_website),
                            selected = mode == 0,
                            onClick = { mode = 0 },
                            modifier = Modifier.weight(1f),
                        )
                        DashboardPill(
                            label = stringResource(R.string.home_dashboard_tab_bookmarks),
                            selected = mode == 1,
                            onClick = { mode = 1 },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                }

                if (editingApp != null || mode == 0) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text(stringResource(R.string.home_dashboard_field_title)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = url,
                        onValueChange = {
                            url = it
                            urlError = null
                        },
                        label = { Text(stringResource(R.string.home_dashboard_field_url)) },
                        placeholder = { Text("https://example.com") },
                        singleLine = true,
                        isError = urlError != null,
                        supportingText = urlError?.let { msg -> { Text(msg) } },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    OutlinedTextField(
                        value = bookmarkFilter,
                        onValueChange = { bookmarkFilter = it },
                        placeholder = { Text(stringResource(R.string.home_dashboard_search_bookmarks)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(10.dp))
                    val filtered = remember(bookmarks, bookmarkFilter) {
                        val q = bookmarkFilter.trim().lowercase()
                        if (q.isEmpty()) {
                            bookmarks
                        } else {
                            bookmarks.filter {
                                it.title.lowercase().contains(q) || it.url.lowercase().contains(q)
                            }
                        }
                    }
                    when {
                        !bookmarksLoaded -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(160.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(28.dp))
                            }
                        }

                        filtered.isEmpty() -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(100.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = stringResource(R.string.home_dashboard_no_bookmarks),
                                    style = FirefoxTheme.typography.body2,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        else -> {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 260.dp),
                            ) {
                                items(filtered, key = { it.url }) { bookmark ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable {
                                                onSelectBookmark(bookmark.title, bookmark.url)
                                            }
                                            .padding(horizontal = 6.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Favicon(
                                            url = bookmark.url,
                                            size = 24.dp,
                                            shape = RoundedCornerShape(6.dp),
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = bookmark.title.ifBlank { bookmark.url },
                                                style = FirefoxTheme.typography.body2,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = bookmark.url,
                                                style = FirefoxTheme.typography.caption,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                                }
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.home_dashboard_cancel))
            }
        },
        confirmButton = {
            if (editingApp != null || mode == 0) {
                TextButton(
                    onClick = {
                        if (onSaveManual(title, url)) {
                            onDismiss()
                        } else {
                            urlError = invalidUrlMsg
                        }
                    },
                ) {
                    Text(
                        text = if (editingApp != null) {
                            stringResource(R.string.home_dashboard_save)
                        } else {
                            stringResource(R.string.home_dashboard_add)
                        },
                    )
                }
            }
        },
    )
}

@Composable
internal fun AddWidgetDialog(
    initialTab: AddWidgetTab,
    fetcher: HomeWidgetFetcher,
    onDismiss: () -> Unit,
    onAddWidget: (HomeWidget) -> Unit,
) {
    var activeTab by remember(initialTab) { mutableStateOf(initialTab) }
    val scope = rememberCoroutineScope()

    // Sports state
    var selectedLeague by remember { mutableStateOf(SportsLeague.NBA) }
    var leagueTeams by remember { mutableStateOf<List<SportsTeamCandidate>>(emptyList()) }
    var teamsLoading by remember { mutableStateOf(false) }
    var teamsError by remember { mutableStateOf(false) }
    var teamQuery by remember { mutableStateOf("") }
    var leagueRetryCounter by remember { mutableIntStateOf(0) }

    // Weather state
    var cityQuery by remember { mutableStateOf("") }
    var cityResults by remember { mutableStateOf<List<WeatherCityCandidate>>(emptyList()) }
    var citySearching by remember { mutableStateOf(false) }
    var citySearched by remember { mutableStateOf(false) }
    var useCelsius by remember { mutableStateOf(false) }

    // RSS state
    var feedUrl by remember { mutableStateOf("") }
    var feedTitle by remember { mutableStateOf("") }
    var feedSubmitting by remember { mutableStateOf(false) }
    var feedError by remember { mutableStateOf<String?>(null) }

    val rssErrorMsg = stringResource(R.string.home_dashboard_rss_not_found)

    LaunchedEffect(activeTab, selectedLeague, leagueRetryCounter) {
        if (activeTab == AddWidgetTab.SPORTS) {
            teamsLoading = true
            teamsError = false
            val teams = fetcher.fetchTeamsForLeague(selectedLeague)
            leagueTeams = teams
            teamsError = teams.isEmpty()
            teamsLoading = false
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.home_dashboard_add_widget_title),
                style = FirefoxTheme.typography.headline6,
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    DashboardPill(
                        label = stringResource(R.string.home_dashboard_widget_sports),
                        selected = activeTab == AddWidgetTab.SPORTS,
                        onClick = { activeTab = AddWidgetTab.SPORTS },
                        modifier = Modifier.weight(1f),
                    )
                    DashboardPill(
                        label = stringResource(R.string.home_dashboard_widget_weather),
                        selected = activeTab == AddWidgetTab.WEATHER,
                        onClick = { activeTab = AddWidgetTab.WEATHER },
                        modifier = Modifier.weight(1f),
                    )
                    DashboardPill(
                        label = stringResource(R.string.home_dashboard_widget_rss),
                        selected = activeTab == AddWidgetTab.RSS,
                        onClick = { activeTab = AddWidgetTab.RSS },
                        modifier = Modifier.weight(1f),
                    )
                }

                Spacer(Modifier.height(14.dp))

                when (activeTab) {
                    AddWidgetTab.SPORTS -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            SportsLeague.entries.forEach { league ->
                                DashboardPill(
                                    label = league.label,
                                    selected = selectedLeague == league,
                                    onClick = { selectedLeague = league },
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = teamQuery,
                            onValueChange = { teamQuery = it },
                            placeholder = { Text(stringResource(R.string.home_dashboard_search_team_hint)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(10.dp))

                        val filteredTeams = remember(leagueTeams, teamQuery) {
                            val q = teamQuery.trim().lowercase()
                            if (q.isEmpty()) {
                                leagueTeams
                            } else {
                                leagueTeams.filter {
                                    it.displayName.lowercase().contains(q) ||
                                        it.abbreviation.lowercase().contains(q)
                                }
                            }
                        }

                        when {
                            teamsLoading -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(160.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                                }
                            }

                            teamsError -> {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(120.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    Text(
                                        text = stringResource(R.string.home_dashboard_widget_load_error),
                                        style = FirefoxTheme.typography.body2,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    TextButton(onClick = { leagueRetryCounter++ }) {
                                        Text(stringResource(R.string.home_dashboard_retry))
                                    }
                                }
                            }

                            else -> {
                                LazyColumn(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 240.dp),
                                ) {
                                    items(filteredTeams, key = { "${it.league.id}:${it.teamId}" }) { team ->
                                        val dotColor = parseAccentColor(team.accentHex)
                                            ?: MaterialTheme.colorScheme.primary
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable {
                                                    onAddWidget(
                                                        HomeWidget.SportsTeam(
                                                            id = UUID.randomUUID().toString(),
                                                            leagueId = team.league.id,
                                                            teamId = team.teamId,
                                                            teamName = team.displayName,
                                                            abbreviation = team.abbreviation,
                                                            accentHex = team.accentHex,
                                                        ),
                                                    )
                                                    onDismiss()
                                                }
                                                .padding(horizontal = 6.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(12.dp)
                                                    .clip(CircleShape)
                                                    .background(dotColor),
                                            )
                                            Spacer(Modifier.width(10.dp))
                                            Text(
                                                text = team.abbreviation,
                                                style = FirefoxTheme.typography.caption,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.width(42.dp),
                                            )
                                            Text(
                                                text = team.displayName,
                                                style = FirefoxTheme.typography.body2,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                        HorizontalDivider(
                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    AddWidgetTab.WEATHER -> {
                        val triggerCitySearch: () -> Unit = {
                            val query = cityQuery.trim()
                            if (query.length >= 2) {
                                scope.launch {
                                    citySearching = true
                                    citySearched = true
                                    cityResults = fetcher.searchCities(query)
                                    citySearching = false
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedTextField(
                                value = cityQuery,
                                onValueChange = { cityQuery = it },
                                placeholder = { Text(stringResource(R.string.home_dashboard_search_city_hint)) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { triggerCitySearch() }),
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = triggerCitySearch) {
                                Icon(
                                    painter = painterResource(iconsR.drawable.mozac_ic_search_24),
                                    contentDescription = stringResource(R.string.home_dashboard_search_action),
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            DashboardPill(
                                label = "F",
                                selected = !useCelsius,
                                onClick = { useCelsius = false },
                            )
                            DashboardPill(
                                label = "C",
                                selected = useCelsius,
                                onClick = { useCelsius = true },
                            )
                        }
                        Spacer(Modifier.height(10.dp))

                        when {
                            citySearching -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(120.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                                }
                            }

                            citySearched && cityResults.isEmpty() -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(100.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = stringResource(R.string.home_dashboard_no_cities),
                                        style = FirefoxTheme.typography.body2,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }

                            else -> {
                                LazyColumn(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 220.dp),
                                ) {
                                    items(
                                        cityResults,
                                        key = { "${it.name}:${it.region}:${it.latitude}:${it.longitude}" },
                                    ) { city ->
                                        val subtitle = listOf(city.region, city.country)
                                            .filter { it.isNotBlank() }
                                            .joinToString(", ")
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable {
                                                    onAddWidget(
                                                        HomeWidget.Weather(
                                                            id = UUID.randomUUID().toString(),
                                                            cityName = city.name,
                                                            region = city.region.ifBlank { city.country },
                                                            latitude = city.latitude,
                                                            longitude = city.longitude,
                                                            useCelsius = useCelsius,
                                                        ),
                                                    )
                                                    onDismiss()
                                                }
                                                .padding(horizontal = 6.dp, vertical = 10.dp),
                                        ) {
                                            Text(
                                                text = city.name,
                                                style = FirefoxTheme.typography.body2,
                                                fontWeight = FontWeight.Medium,
                                            )
                                            if (subtitle.isNotEmpty()) {
                                                Text(
                                                    text = subtitle,
                                                    style = FirefoxTheme.typography.caption,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                        HorizontalDivider(
                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    AddWidgetTab.RSS -> {
                        OutlinedTextField(
                            value = feedUrl,
                            onValueChange = {
                                feedUrl = it
                                feedError = null
                            },
                            label = { Text(stringResource(R.string.home_dashboard_rss_url_label)) },
                            placeholder = { Text("https://example.com/feed.xml") },
                            singleLine = true,
                            isError = feedError != null,
                            supportingText = feedError?.let { msg -> { Text(msg) } },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = feedTitle,
                            onValueChange = { feedTitle = it },
                            label = { Text(stringResource(R.string.home_dashboard_rss_title_optional)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (feedSubmitting) {
                            Spacer(Modifier.height(12.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.home_dashboard_rss_checking),
                                    style = FirefoxTheme.typography.caption,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.home_dashboard_cancel))
            }
        },
        confirmButton = {
            if (activeTab == AddWidgetTab.RSS) {
                TextButton(
                    enabled = !feedSubmitting && feedUrl.isNotBlank(),
                    onClick = {
                        scope.launch {
                            feedSubmitting = true
                            feedError = null
                            val result = fetcher.resolveFeedInfo(feedUrl)
                            feedSubmitting = false
                            result.onSuccess { (resolvedUrl, discoveredTitle) ->
                                val siteUrl = HomeDashboardStorage.normalizeHttpUrl(feedUrl) ?: resolvedUrl
                                onAddWidget(
                                    HomeWidget.RssFeed(
                                        id = UUID.randomUUID().toString(),
                                        title = feedTitle.trim().ifEmpty { discoveredTitle },
                                        feedUrl = resolvedUrl,
                                        siteUrl = siteUrl,
                                    ),
                                )
                                onDismiss()
                            }.onFailure {
                                feedError = rssErrorMsg
                            }
                        }
                    },
                ) {
                    Text(stringResource(R.string.home_dashboard_add))
                }
            }
        },
    )
}

@Composable
internal fun DashboardPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f)
    }
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val borderColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    }

    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(50),
        color = containerColor,
        border = BorderStroke(0.75.dp, borderColor),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = FirefoxTheme.typography.caption,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

internal fun parseAccentColor(hex: String?): Color? {
    if (hex.isNullOrBlank()) return null
    val cleaned = hex.trim().removePrefix("#")
    if (cleaned.length != 6) return null
    return try {
        Color(android.graphics.Color.parseColor("#$cleaned"))
    } catch (_: IllegalArgumentException) {
        null
    }
}

private fun collectBookmarks(node: BookmarkNode?): List<BookmarkCandidate> {
    if (node == null) return emptyList()
    val result = mutableListOf<BookmarkCandidate>()
    fun walk(current: BookmarkNode) {
        if (current.type == BookmarkNodeType.ITEM) {
            val url = current.url
            if (!url.isNullOrBlank() && HomeDashboardStorage.normalizeHttpUrl(url) != null) {
                result.add(
                    BookmarkCandidate(
                        title = current.title?.takeIf { it.isNotBlank() }
                            ?: HomeDashboardStorage.deriveTitleFromUrl(url),
                        url = url,
                    ),
                )
            }
        }
        current.children?.forEach(::walk)
    }
    walk(node)
    return result.distinctBy { HomeDashboardStorage.normalizeForCompare(it.url) }
}
