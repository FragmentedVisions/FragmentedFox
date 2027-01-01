/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.home.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mozilla.appservices.places.BookmarkRoot
import mozilla.components.concept.storage.BookmarkNode
import mozilla.components.concept.storage.BookmarkNodeType
import mozilla.components.concept.storage.BookmarksStorage
import org.mozilla.fenix.R
import org.mozilla.fenix.compose.Favicon
import org.mozilla.fenix.theme.FirefoxTheme
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import mozilla.components.ui.icons.R as iconsR

internal enum class AddWidgetTab {
    SPORTS,
    WEATHER,
    RSS,
    NOTE,
    COUNTDOWN,
    CHECKLIST,
    WORLD_CLOCK,
    BOOKMARK_FOLDER,
}

internal val CURATED_TIME_ZONES: List<WorldClockZone> = listOf(
    WorldClockZone("America/New_York", "New York"),
    WorldClockZone("America/Chicago", "Chicago"),
    WorldClockZone("America/Denver", "Denver"),
    WorldClockZone("America/Los_Angeles", "Los Angeles"),
    WorldClockZone("America/Anchorage", "Anchorage"),
    WorldClockZone("Pacific/Honolulu", "Honolulu"),
    WorldClockZone("America/Toronto", "Toronto"),
    WorldClockZone("America/Mexico_City", "Mexico City"),
    WorldClockZone("America/Sao_Paulo", "Sao Paulo"),
    WorldClockZone("America/Argentina/Buenos_Aires", "Buenos Aires"),
    WorldClockZone("Europe/London", "London"),
    WorldClockZone("Europe/Dublin", "Dublin"),
    WorldClockZone("Europe/Paris", "Paris"),
    WorldClockZone("Europe/Berlin", "Berlin"),
    WorldClockZone("Europe/Madrid", "Madrid"),
    WorldClockZone("Europe/Rome", "Rome"),
    WorldClockZone("Europe/Amsterdam", "Amsterdam"),
    WorldClockZone("Europe/Stockholm", "Stockholm"),
    WorldClockZone("Europe/Warsaw", "Warsaw"),
    WorldClockZone("Europe/Athens", "Athens"),
    WorldClockZone("Europe/Istanbul", "Istanbul"),
    WorldClockZone("Africa/Cairo", "Cairo"),
    WorldClockZone("Africa/Lagos", "Lagos"),
    WorldClockZone("Africa/Johannesburg", "Johannesburg"),
    WorldClockZone("Asia/Dubai", "Dubai"),
    WorldClockZone("Asia/Kolkata", "India (IST)"),
    WorldClockZone("Asia/Bangkok", "Bangkok"),
    WorldClockZone("Asia/Singapore", "Singapore"),
    WorldClockZone("Asia/Shanghai", "Shanghai"),
    WorldClockZone("Asia/Hong_Kong", "Hong Kong"),
    WorldClockZone("Asia/Seoul", "Seoul"),
    WorldClockZone("Asia/Tokyo", "Tokyo"),
    WorldClockZone("Australia/Perth", "Perth"),
    WorldClockZone("Australia/Sydney", "Sydney"),
    WorldClockZone("Pacific/Auckland", "Auckland"),
    WorldClockZone("UTC", "UTC"),
)

internal val DASHBOARD_ACCENT_SWATCHES: List<String?> = listOf(
    null,
    "D4122A",
    "2E7DFF",
    "22A06B",
    "E09F1F",
    "8B5CF6",
)

@Composable
internal fun AddOrEditPinnedAppDialog(
    editingApp: PinnedApp?,
    bookmarksStorage: BookmarksStorage,
    onDismiss: () -> Unit,
    onSaveManual: (title: String, url: String, accentHex: String?) -> AppSaveResult,
    onSelectBookmark: (title: String, url: String) -> Unit,
) {
    var mode by remember { mutableStateOf(0) }
    var title by remember(editingApp) { mutableStateOf(editingApp?.title.orEmpty()) }
    var url by remember(editingApp) { mutableStateOf(editingApp?.url.orEmpty()) }
    var accentHex by remember(editingApp) { mutableStateOf(editingApp?.accentHex) }
    var urlError by remember { mutableStateOf<String?>(null) }

    var bookmarks by remember { mutableStateOf<List<BookmarkCandidate>>(emptyList()) }
    var bookmarksLoaded by remember { mutableStateOf(false) }
    var bookmarkFilter by remember { mutableStateOf("") }

    val invalidUrlMsg = stringResource(R.string.home_dashboard_invalid_url)
    val duplicateUrlMsg = stringResource(R.string.home_dashboard_app_duplicate_url)
    val limitReachedMsg = stringResource(
        R.string.home_dashboard_app_limit_reached,
        HomeDashboardStorage.MAX_PINNED_APPS,
    )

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
        shape = RoundedCornerShape(16.dp),
        containerColor = MaterialTheme.colorScheme.surfaceBright,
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
                    Spacer(Modifier.height(12.dp))
                    AccentColorPickerRow(
                        selectedHex = accentHex,
                        onSelect = { accentHex = it },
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
                        when (onSaveManual(title, url, accentHex)) {
                            AppSaveResult.SAVED -> onDismiss()
                            AppSaveResult.INVALID_URL -> urlError = invalidUrlMsg
                            AppSaveResult.DUPLICATE -> urlError = duplicateUrlMsg
                            AppSaveResult.LIMIT_REACHED -> urlError = limitReachedMsg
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
internal fun EditQuickNoteDialog(
    note: HomeWidget.QuickNote,
    onDismiss: () -> Unit,
    onSave: (HomeWidget.QuickNote) -> Unit,
) {
    var title by remember(note) { mutableStateOf(note.title) }
    var body by remember(note) { mutableStateOf(note.body) }
    var accentHex by remember(note) { mutableStateOf(note.accentHex) }

    AlertDialog(
        shape = RoundedCornerShape(16.dp),
        containerColor = MaterialTheme.colorScheme.surfaceBright,
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.home_dashboard_note_edit_title),
                style = FirefoxTheme.typography.headline6,
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.home_dashboard_note_title_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = body,
                    onValueChange = { body = it },
                    label = { Text(stringResource(R.string.home_dashboard_note_body_label)) },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                AccentColorPickerRow(
                    selectedHex = accentHex,
                    onSelect = { accentHex = it },
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.home_dashboard_cancel))
            }
        },
        confirmButton = {
            TextButton(
                enabled = title.isNotBlank() || body.isNotBlank(),
                onClick = {
                    onSave(
                        note.copy(
                            title = title.trim(),
                            body = body.trimEnd(),
                            accentHex = accentHex,
                        ),
                    )
                    onDismiss()
                },
            ) {
                Text(stringResource(R.string.home_dashboard_save))
            }
        },
    )
}

@Composable
internal fun EditCountdownDialog(
    countdown: HomeWidget.Countdown,
    onDismiss: () -> Unit,
    onSave: (HomeWidget.Countdown) -> Unit,
) {
    var title by remember(countdown) { mutableStateOf(countdown.title) }
    var targetDate by remember(countdown) { mutableStateOf(countdown.targetDate) }
    var accentHex by remember(countdown) { mutableStateOf(countdown.accentHex) }
    var dateError by remember { mutableStateOf<String?>(null) }

    val invalidDateMsg = stringResource(R.string.home_dashboard_countdown_invalid_date)

    AlertDialog(
        shape = RoundedCornerShape(16.dp),
        containerColor = MaterialTheme.colorScheme.surfaceBright,
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.home_dashboard_countdown_edit_title),
                style = FirefoxTheme.typography.headline6,
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.home_dashboard_countdown_title_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = targetDate,
                    onValueChange = {
                        targetDate = it
                        dateError = null
                    },
                    label = { Text(stringResource(R.string.home_dashboard_countdown_date_label)) },
                    placeholder = { Text("2027-06-15") },
                    singleLine = true,
                    isError = dateError != null,
                    supportingText = dateError?.let { msg -> { Text(msg) } },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                AccentColorPickerRow(
                    selectedHex = accentHex,
                    onSelect = { accentHex = it },
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.home_dashboard_cancel))
            }
        },
        confirmButton = {
            TextButton(
                enabled = title.isNotBlank() && targetDate.isNotBlank(),
                onClick = {
                    val trimmed = targetDate.trim()
                    if (isValidIsoDate(trimmed)) {
                        onSave(
                            countdown.copy(
                                title = title.trim(),
                                targetDate = trimmed,
                                accentHex = accentHex,
                            ),
                        )
                        onDismiss()
                    } else {
                        dateError = invalidDateMsg
                    }
                },
            ) {
                Text(stringResource(R.string.home_dashboard_save))
            }
        },
    )
}

@Composable
internal fun AddWidgetDialog(
    initialTab: AddWidgetTab,
    fetcher: HomeWidgetFetcher,
    bookmarksStorage: BookmarksStorage,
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
    var citySearchJob by remember { mutableStateOf<Job?>(null) }
    var useCelsius by remember { mutableStateOf(false) }

    // RSS state
    var feedUrl by remember { mutableStateOf("") }
    var feedTitle by remember { mutableStateOf("") }
    var feedSubmitting by remember { mutableStateOf(false) }
    var feedError by remember { mutableStateOf<String?>(null) }

    // Quick Note state
    var noteTitle by remember { mutableStateOf("") }
    var noteBody by remember { mutableStateOf("") }
    var noteAccentHex by remember { mutableStateOf<String?>(null) }

    // Countdown state
    var countdownTitle by remember { mutableStateOf("") }
    var countdownDate by remember { mutableStateOf("") }
    var countdownAccentHex by remember { mutableStateOf<String?>(null) }
    var countdownDateError by remember { mutableStateOf<String?>(null) }

    // Checklist state
    var checklistTitle by remember { mutableStateOf("") }
    var checklistItemInput by remember { mutableStateOf("") }
    var checklistItems by remember { mutableStateOf<List<ChecklistItem>>(emptyList()) }
    var checklistAccentHex by remember { mutableStateOf<String?>(null) }

    // World Clock state
    var clockTitle by remember { mutableStateOf("") }
    var clockQuery by remember { mutableStateOf("") }
    var clockSelectedZones by remember {
        mutableStateOf(
            listOf(
                WorldClockZone("America/New_York", "New York"),
                WorldClockZone("Europe/London", "London"),
            ),
        )
    }
    var clockUse24Hour by remember { mutableStateOf(false) }
    var clockAccentHex by remember { mutableStateOf<String?>(null) }

    // Bookmark Folder state
    var folderTitle by remember { mutableStateOf("") }
    var folderAccentHex by remember { mutableStateOf<String?>(null) }
    var foldersLoaded by remember { mutableStateOf(false) }
    var bookmarkFolders by remember { mutableStateOf<List<BookmarkFolderCandidate>>(emptyList()) }

    val rssErrorMsg = stringResource(R.string.home_dashboard_rss_not_found)
    val invalidDateMsg = stringResource(R.string.home_dashboard_countdown_invalid_date)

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

    LaunchedEffect(activeTab) {
        if (activeTab == AddWidgetTab.BOOKMARK_FOLDER && !foldersLoaded) {
            val loaded = withContext(Dispatchers.IO) {
                val root = bookmarksStorage.getTree(BookmarkRoot.Root.id, recursive = true).getOrNull()
                collectBookmarkFolders(root)
            }
            bookmarkFolders = loaded
            foldersLoaded = true
        }
    }

    AlertDialog(
        shape = RoundedCornerShape(16.dp),
        containerColor = MaterialTheme.colorScheme.surfaceBright,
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    DashboardPill(
                        label = stringResource(R.string.home_dashboard_widget_sports),
                        selected = activeTab == AddWidgetTab.SPORTS,
                        onClick = { activeTab = AddWidgetTab.SPORTS },
                    )
                    DashboardPill(
                        label = stringResource(R.string.home_dashboard_widget_weather),
                        selected = activeTab == AddWidgetTab.WEATHER,
                        onClick = { activeTab = AddWidgetTab.WEATHER },
                    )
                    DashboardPill(
                        label = stringResource(R.string.home_dashboard_widget_rss),
                        selected = activeTab == AddWidgetTab.RSS,
                        onClick = { activeTab = AddWidgetTab.RSS },
                    )
                    DashboardPill(
                        label = stringResource(R.string.home_dashboard_widget_note),
                        selected = activeTab == AddWidgetTab.NOTE,
                        onClick = { activeTab = AddWidgetTab.NOTE },
                    )
                    DashboardPill(
                        label = stringResource(R.string.home_dashboard_widget_countdown),
                        selected = activeTab == AddWidgetTab.COUNTDOWN,
                        onClick = { activeTab = AddWidgetTab.COUNTDOWN },
                    )
                    DashboardPill(
                        label = stringResource(R.string.home_dashboard_widget_checklist),
                        selected = activeTab == AddWidgetTab.CHECKLIST,
                        onClick = { activeTab = AddWidgetTab.CHECKLIST },
                    )
                    DashboardPill(
                        label = stringResource(R.string.home_dashboard_widget_world_clock),
                        selected = activeTab == AddWidgetTab.WORLD_CLOCK,
                        onClick = { activeTab = AddWidgetTab.WORLD_CLOCK },
                    )
                    DashboardPill(
                        label = stringResource(R.string.home_dashboard_widget_bookmark_folder),
                        selected = activeTab == AddWidgetTab.BOOKMARK_FOLDER,
                        onClick = { activeTab = AddWidgetTab.BOOKMARK_FOLDER },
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
                                citySearchJob?.cancel()
                                citySearchJob = scope.launch {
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
                                        key = { "${it.name}|${it.region}|${it.country}|${it.latitude}|${it.longitude}" },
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

                    AddWidgetTab.NOTE -> {
                        OutlinedTextField(
                            value = noteTitle,
                            onValueChange = { noteTitle = it },
                            label = { Text(stringResource(R.string.home_dashboard_note_title_label)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = noteBody,
                            onValueChange = { noteBody = it },
                            label = { Text(stringResource(R.string.home_dashboard_note_body_label)) },
                            minLines = 3,
                            maxLines = 6,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(12.dp))
                        AccentColorPickerRow(
                            selectedHex = noteAccentHex,
                            onSelect = { noteAccentHex = it },
                        )
                    }

                    AddWidgetTab.COUNTDOWN -> {
                        OutlinedTextField(
                            value = countdownTitle,
                            onValueChange = { countdownTitle = it },
                            label = { Text(stringResource(R.string.home_dashboard_countdown_title_label)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = countdownDate,
                            onValueChange = {
                                countdownDate = it
                                countdownDateError = null
                            },
                            label = { Text(stringResource(R.string.home_dashboard_countdown_date_label)) },
                            placeholder = { Text("2027-06-15") },
                            singleLine = true,
                            isError = countdownDateError != null,
                            supportingText = countdownDateError?.let { msg -> { Text(msg) } },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(12.dp))
                        AccentColorPickerRow(
                            selectedHex = countdownAccentHex,
                            onSelect = { countdownAccentHex = it },
                        )
                    }

                    AddWidgetTab.CHECKLIST -> {
                        ChecklistEditorContent(
                            title = checklistTitle,
                            onTitleChange = { checklistTitle = it },
                            itemInput = checklistItemInput,
                            onItemInputChange = { checklistItemInput = it },
                            items = checklistItems,
                            onItemsChange = { checklistItems = it },
                            accentHex = checklistAccentHex,
                            onAccentChange = { checklistAccentHex = it },
                        )
                    }

                    AddWidgetTab.WORLD_CLOCK -> {
                        WorldClockEditorContent(
                            title = clockTitle,
                            onTitleChange = { clockTitle = it },
                            query = clockQuery,
                            onQueryChange = { clockQuery = it },
                            selectedZones = clockSelectedZones,
                            onSelectedZonesChange = { clockSelectedZones = it },
                            use24Hour = clockUse24Hour,
                            onUse24HourChange = { clockUse24Hour = it },
                            accentHex = clockAccentHex,
                            onAccentChange = { clockAccentHex = it },
                        )
                    }

                    AddWidgetTab.BOOKMARK_FOLDER -> {
                        OutlinedTextField(
                            value = folderTitle,
                            onValueChange = { folderTitle = it },
                            label = { Text(stringResource(R.string.home_dashboard_bookmark_folder_title_label)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(10.dp))
                        AccentColorPickerRow(
                            selectedHex = folderAccentHex,
                            onSelect = { folderAccentHex = it },
                        )
                        Spacer(Modifier.height(12.dp))
                        when {
                            !foldersLoaded -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(120.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                                }
                            }

                            bookmarkFolders.isEmpty() -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(100.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = stringResource(R.string.home_dashboard_bookmark_folder_no_folders),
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
                                    items(bookmarkFolders, key = { it.guid }) { folder ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable {
                                                    onAddWidget(
                                                        HomeWidget.BookmarkFolder(
                                                            id = UUID.randomUUID().toString(),
                                                            title = folderTitle.trim().ifEmpty { folder.title },
                                                            folderGuid = folder.guid,
                                                            accentHex = folderAccentHex,
                                                        ),
                                                    )
                                                    onDismiss()
                                                }
                                                .padding(horizontal = 6.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(
                                                painter = painterResource(iconsR.drawable.mozac_ic_folder_24),
                                                contentDescription = null,
                                                tint = parseAccentColor(folderAccentHex)
                                                    ?: MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(20.dp),
                                            )
                                            Spacer(Modifier.width(10.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = folder.title,
                                                    style = FirefoxTheme.typography.body2,
                                                    fontWeight = FontWeight.Medium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = stringResource(
                                                        R.string.home_dashboard_bookmark_folder_count,
                                                        folder.itemCount,
                                                    ),
                                                    style = FirefoxTheme.typography.caption,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.home_dashboard_cancel))
            }
        },
        confirmButton = {
            when (activeTab) {
                AddWidgetTab.RSS -> {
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

                AddWidgetTab.NOTE -> {
                    TextButton(
                        enabled = noteTitle.isNotBlank() || noteBody.isNotBlank(),
                        onClick = {
                            onAddWidget(
                                HomeWidget.QuickNote(
                                    id = UUID.randomUUID().toString(),
                                    title = noteTitle.trim(),
                                    body = noteBody.trimEnd(),
                                    accentHex = noteAccentHex,
                                ),
                            )
                            onDismiss()
                        },
                    ) {
                        Text(stringResource(R.string.home_dashboard_add))
                    }
                }

                AddWidgetTab.COUNTDOWN -> {
                    TextButton(
                        enabled = countdownTitle.isNotBlank() && countdownDate.isNotBlank(),
                        onClick = {
                            val trimmed = countdownDate.trim()
                            if (isValidIsoDate(trimmed)) {
                                onAddWidget(
                                    HomeWidget.Countdown(
                                        id = UUID.randomUUID().toString(),
                                        title = countdownTitle.trim(),
                                        targetDate = trimmed,
                                        accentHex = countdownAccentHex,
                                    ),
                                )
                                onDismiss()
                            } else {
                                countdownDateError = invalidDateMsg
                            }
                        },
                    ) {
                        Text(stringResource(R.string.home_dashboard_add))
                    }
                }

                AddWidgetTab.CHECKLIST -> {
                    TextButton(
                        enabled = checklistTitle.isNotBlank() || checklistItems.isNotEmpty() || checklistItemInput.isNotBlank(),
                        onClick = {
                            val pendingText = checklistItemInput.trim()
                            val finalItems = if (
                                pendingText.isNotEmpty() &&
                                checklistItems.size < HomeDashboardStorage.MAX_CHECKLIST_ITEMS
                            ) {
                                checklistItems + ChecklistItem(
                                    id = UUID.randomUUID().toString(),
                                    text = pendingText,
                                )
                            } else {
                                checklistItems
                            }
                            onAddWidget(
                                HomeWidget.Checklist(
                                    id = UUID.randomUUID().toString(),
                                    title = checklistTitle.trim(),
                                    items = finalItems,
                                    accentHex = checklistAccentHex,
                                ),
                            )
                            onDismiss()
                        },
                    ) {
                        Text(stringResource(R.string.home_dashboard_add))
                    }
                }

                AddWidgetTab.WORLD_CLOCK -> {
                    TextButton(
                        enabled = clockSelectedZones.isNotEmpty(),
                        onClick = {
                            onAddWidget(
                                HomeWidget.WorldClock(
                                    id = UUID.randomUUID().toString(),
                                    title = clockTitle.trim(),
                                    zones = clockSelectedZones,
                                    use24Hour = clockUse24Hour,
                                    accentHex = clockAccentHex,
                                ),
                            )
                            onDismiss()
                        },
                    ) {
                        Text(stringResource(R.string.home_dashboard_add))
                    }
                }

                AddWidgetTab.SPORTS, AddWidgetTab.WEATHER, AddWidgetTab.BOOKMARK_FOLDER -> Unit
            }
        },
    )
}

@Composable
internal fun AccentColorPickerRow(
    selectedHex: String?,
    onSelect: (String?) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.home_dashboard_tile_color_label),
            style = FirefoxTheme.typography.caption,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DASHBOARD_ACCENT_SWATCHES.forEach { hex ->
                val isSelected = selectedHex.equals(hex, ignoreCase = true)
                val fillColor = parseAccentColor(hex) ?: MaterialTheme.colorScheme.surfaceContainerHighest
                val borderColor = if (isSelected) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                }
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(fillColor)
                        .border(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = borderColor,
                            shape = CircleShape,
                        )
                        .clickable { onSelect(hex) },
                    contentAlignment = Alignment.Center,
                ) {
                    if (isSelected) {
                        Icon(
                            painter = painterResource(iconsR.drawable.mozac_ic_checkmark_16),
                            contentDescription = if (hex == null) {
                                stringResource(R.string.home_dashboard_color_default)
                            } else {
                                null
                            },
                            tint = if (hex == null) MaterialTheme.colorScheme.onSurface else Color.White,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
        }
    }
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

internal fun isValidIsoDate(raw: String): Boolean {
    if (!Regex("""^\d{4}-\d{2}-\d{2}$""").matches(raw)) return false
    return try {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        fmt.isLenient = false
        fmt.parse(raw) != null
    } catch (_: ParseException) {
        false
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

private fun collectBookmarkFolders(node: BookmarkNode?): List<BookmarkFolderCandidate> {
    if (node == null) return emptyList()
    val result = mutableListOf<BookmarkFolderCandidate>()
    fun walk(current: BookmarkNode) {
        if (current.type == BookmarkNodeType.FOLDER && current.guid != BookmarkRoot.Root.id) {
            val title = current.title?.takeIf { it.isNotBlank() }
            if (title != null) {
                val count = current.children.orEmpty().count { child ->
                    child.type == BookmarkNodeType.ITEM &&
                        !child.url.isNullOrBlank() &&
                        HomeDashboardStorage.normalizeHttpUrl(child.url.orEmpty()) != null
                }
                result.add(
                    BookmarkFolderCandidate(
                        guid = current.guid,
                        title = title,
                        itemCount = count,
                    ),
                )
            }
        }
        current.children?.forEach(::walk)
    }
    walk(node)
    return result
}

@Composable
internal fun ChecklistEditorContent(
    title: String,
    onTitleChange: (String) -> Unit,
    itemInput: String,
    onItemInputChange: (String) -> Unit,
    items: List<ChecklistItem>,
    onItemsChange: (List<ChecklistItem>) -> Unit,
    accentHex: String?,
    onAccentChange: (String?) -> Unit,
) {
    val atLimit = items.size >= HomeDashboardStorage.MAX_CHECKLIST_ITEMS
    val addItem: () -> Unit = {
        val text = itemInput.trim()
        if (text.isNotEmpty() && !atLimit) {
            onItemsChange(items + ChecklistItem(id = UUID.randomUUID().toString(), text = text))
            onItemInputChange("")
        }
    }

    OutlinedTextField(
        value = title,
        onValueChange = onTitleChange,
        label = { Text(stringResource(R.string.home_dashboard_checklist_title_label)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(10.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        OutlinedTextField(
            value = itemInput,
            onValueChange = onItemInputChange,
            placeholder = { Text(stringResource(R.string.home_dashboard_checklist_item_hint)) },
            singleLine = true,
            enabled = !atLimit,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { addItem() }),
            modifier = Modifier.weight(1f),
        )
        TextButton(
            onClick = addItem,
            enabled = itemInput.isNotBlank() && !atLimit,
        ) {
            Text(stringResource(R.string.home_dashboard_checklist_add_item))
        }
    }
    if (atLimit) {
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(
                R.string.home_dashboard_checklist_limit_reached,
                HomeDashboardStorage.MAX_CHECKLIST_ITEMS,
            ),
            style = FirefoxTheme.typography.caption,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (items.isNotEmpty()) {
        Spacer(Modifier.height(8.dp))
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 180.dp),
        ) {
            items(items, key = { it.id }) { item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = item.checked,
                        onCheckedChange = { checked ->
                            onItemsChange(
                                items.map { if (it.id == item.id) it.copy(checked = checked) else it },
                            )
                        },
                    )
                    Text(
                        text = item.text,
                        style = FirefoxTheme.typography.body2,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = { onItemsChange(items.filterNot { it.id == item.id }) },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            painter = painterResource(iconsR.drawable.mozac_ic_cross_20),
                            contentDescription = stringResource(R.string.home_dashboard_checklist_remove_item),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
    }
    Spacer(Modifier.height(10.dp))
    AccentColorPickerRow(
        selectedHex = accentHex,
        onSelect = onAccentChange,
    )
}

@Composable
internal fun WorldClockEditorContent(
    title: String,
    onTitleChange: (String) -> Unit,
    query: String,
    onQueryChange: (String) -> Unit,
    selectedZones: List<WorldClockZone>,
    onSelectedZonesChange: (List<WorldClockZone>) -> Unit,
    use24Hour: Boolean,
    onUse24HourChange: (Boolean) -> Unit,
    accentHex: String?,
    onAccentChange: (String?) -> Unit,
) {
    val selectedIds = remember(selectedZones) { selectedZones.map { it.zoneId }.toSet() }
    val filteredZones = remember(query) {
        val needle = query.trim().lowercase(Locale.ROOT)
        if (needle.isEmpty()) {
            CURATED_TIME_ZONES
        } else {
            CURATED_TIME_ZONES.filter {
                it.label.lowercase(Locale.ROOT).contains(needle) ||
                    it.zoneId.lowercase(Locale.ROOT).contains(needle)
            }
        }
    }
    val atLimit = selectedZones.size >= HomeDashboardStorage.MAX_WORLD_CLOCK_ZONES

    OutlinedTextField(
        value = title,
        onValueChange = onTitleChange,
        label = { Text(stringResource(R.string.home_dashboard_world_clock_title_label)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(8.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = stringResource(R.string.home_dashboard_world_clock_24h_toggle),
            style = FirefoxTheme.typography.body2,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Switch(
            checked = use24Hour,
            onCheckedChange = onUse24HourChange,
        )
    }
    Spacer(Modifier.height(8.dp))
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = { Text(stringResource(R.string.home_dashboard_world_clock_search_hint)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    if (atLimit) {
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(
                R.string.home_dashboard_world_clock_limit_reached,
                HomeDashboardStorage.MAX_WORLD_CLOCK_ZONES,
            ),
            style = FirefoxTheme.typography.caption,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Spacer(Modifier.height(8.dp))
    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 180.dp),
    ) {
        items(filteredZones, key = { it.zoneId }) { zone ->
            val isSelected = zone.zoneId in selectedIds
            val canToggle = isSelected || !atLimit
            val offsetLabel = remember(zone.zoneId) {
                val tz = TimeZone.getTimeZone(zone.zoneId)
                val offsetMinutes = tz.getOffset(System.currentTimeMillis()) / 60_000
                val sign = if (offsetMinutes >= 0) "+" else "-"
                val absMinutes = kotlin.math.abs(offsetMinutes)
                val hours = absMinutes / 60
                val mins = absMinutes % 60
                if (mins == 0) {
                    "UTC$sign$hours"
                } else {
                    String.format(Locale.US, "UTC%s%d:%02d", sign, hours, mins)
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = canToggle) {
                        if (isSelected) {
                            onSelectedZonesChange(selectedZones.filterNot { it.zoneId == zone.zoneId })
                        } else if (!atLimit) {
                            onSelectedZonesChange(selectedZones + zone)
                        }
                    }
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = isSelected,
                    enabled = canToggle,
                    onCheckedChange = { checked ->
                        if (checked && !atLimit && !isSelected) {
                            onSelectedZonesChange(selectedZones + zone)
                        } else if (!checked) {
                            onSelectedZonesChange(selectedZones.filterNot { it.zoneId == zone.zoneId })
                        }
                    },
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = zone.label,
                        style = FirefoxTheme.typography.body2,
                        color = if (canToggle) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = offsetLabel,
                        style = FirefoxTheme.typography.caption,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
    Spacer(Modifier.height(10.dp))
    AccentColorPickerRow(
        selectedHex = accentHex,
        onSelect = onAccentChange,
    )
}

@Composable
internal fun EditChecklistDialog(
    checklist: HomeWidget.Checklist,
    onDismiss: () -> Unit,
    onSave: (HomeWidget.Checklist) -> Unit,
) {
    var title by remember(checklist.id) { mutableStateOf(checklist.title) }
    var itemInput by remember(checklist.id) { mutableStateOf("") }
    var items by remember(checklist.id) { mutableStateOf(checklist.items) }
    var accentHex by remember(checklist.id) { mutableStateOf(checklist.accentHex) }

    AlertDialog(
        shape = RoundedCornerShape(16.dp),
        containerColor = MaterialTheme.colorScheme.surfaceBright,
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.home_dashboard_checklist_edit_title),
                style = FirefoxTheme.typography.headline6,
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                ChecklistEditorContent(
                    title = title,
                    onTitleChange = { title = it },
                    itemInput = itemInput,
                    onItemInputChange = { itemInput = it },
                    items = items,
                    onItemsChange = { items = it },
                    accentHex = accentHex,
                    onAccentChange = { accentHex = it },
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.home_dashboard_cancel))
            }
        },
        confirmButton = {
            TextButton(
                enabled = title.isNotBlank() || items.isNotEmpty() || itemInput.isNotBlank(),
                onClick = {
                    val pendingText = itemInput.trim()
                    val finalItems = if (
                        pendingText.isNotEmpty() &&
                        items.size < HomeDashboardStorage.MAX_CHECKLIST_ITEMS
                    ) {
                        items + ChecklistItem(
                            id = UUID.randomUUID().toString(),
                            text = pendingText,
                        )
                    } else {
                        items
                    }
                    onSave(
                        checklist.copy(
                            title = title.trim(),
                            items = finalItems,
                            accentHex = accentHex,
                        ),
                    )
                    onDismiss()
                },
            ) {
                Text(stringResource(R.string.home_dashboard_save))
            }
        },
    )
}

@Composable
internal fun EditWorldClockDialog(
    worldClock: HomeWidget.WorldClock,
    onDismiss: () -> Unit,
    onSave: (HomeWidget.WorldClock) -> Unit,
) {
    var title by remember(worldClock.id) { mutableStateOf(worldClock.title) }
    var query by remember(worldClock.id) { mutableStateOf("") }
    var selectedZones by remember(worldClock.id) { mutableStateOf(worldClock.zones) }
    var use24Hour by remember(worldClock.id) { mutableStateOf(worldClock.use24Hour) }
    var accentHex by remember(worldClock.id) { mutableStateOf(worldClock.accentHex) }

    AlertDialog(
        shape = RoundedCornerShape(16.dp),
        containerColor = MaterialTheme.colorScheme.surfaceBright,
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.home_dashboard_world_clock_edit_title),
                style = FirefoxTheme.typography.headline6,
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                WorldClockEditorContent(
                    title = title,
                    onTitleChange = { title = it },
                    query = query,
                    onQueryChange = { query = it },
                    selectedZones = selectedZones,
                    onSelectedZonesChange = { selectedZones = it },
                    use24Hour = use24Hour,
                    onUse24HourChange = { use24Hour = it },
                    accentHex = accentHex,
                    onAccentChange = { accentHex = it },
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.home_dashboard_cancel))
            }
        },
        confirmButton = {
            TextButton(
                enabled = selectedZones.isNotEmpty(),
                onClick = {
                    onSave(
                        worldClock.copy(
                            title = title.trim(),
                            zones = selectedZones,
                            use24Hour = use24Hour,
                            accentHex = accentHex,
                        ),
                    )
                    onDismiss()
                },
            ) {
                Text(stringResource(R.string.home_dashboard_save))
            }
        },
    )
}

@Composable
internal fun EditBookmarkFolderDialog(
    widget: HomeWidget.BookmarkFolder,
    bookmarksStorage: BookmarksStorage,
    onDismiss: () -> Unit,
    onSave: (HomeWidget.BookmarkFolder) -> Unit,
) {
    var title by remember(widget.id) { mutableStateOf(widget.title) }
    var selectedGuid by remember(widget.id) { mutableStateOf(widget.folderGuid) }
    var accentHex by remember(widget.id) { mutableStateOf(widget.accentHex) }
    var loaded by remember { mutableStateOf(false) }
    var folders by remember { mutableStateOf<List<BookmarkFolderCandidate>>(emptyList()) }

    LaunchedEffect(widget.id) {
        val result = withContext(Dispatchers.IO) {
            val root = bookmarksStorage.getTree(BookmarkRoot.Root.id, recursive = true).getOrNull()
            collectBookmarkFolders(root)
        }
        folders = result
        loaded = true
    }

    AlertDialog(
        shape = RoundedCornerShape(16.dp),
        containerColor = MaterialTheme.colorScheme.surfaceBright,
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.home_dashboard_bookmark_folder_edit_title),
                style = FirefoxTheme.typography.headline6,
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.home_dashboard_bookmark_folder_title_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                AccentColorPickerRow(
                    selectedHex = accentHex,
                    onSelect = { accentHex = it },
                )
                Spacer(Modifier.height(12.dp))
                when {
                    !loaded -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(100.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(28.dp))
                        }
                    }

                    folders.isEmpty() -> {
                        Text(
                            text = stringResource(R.string.home_dashboard_bookmark_folder_no_folders),
                            style = FirefoxTheme.typography.body2,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    else -> {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 200.dp),
                        ) {
                            items(folders, key = { it.guid }) { folder ->
                                val isSelected = folder.guid == selectedGuid
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            if (isSelected) {
                                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                            } else {
                                                Color.Transparent
                                            },
                                        )
                                        .clickable {
                                            selectedGuid = folder.guid
                                            if (title.isBlank()) {
                                                title = folder.title
                                            }
                                        }
                                        .padding(horizontal = 8.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        painter = painterResource(iconsR.drawable.mozac_ic_folder_24),
                                        contentDescription = null,
                                        tint = if (isSelected) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = folder.title,
                                            style = FirefoxTheme.typography.body2,
                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = stringResource(
                                                R.string.home_dashboard_bookmark_folder_count,
                                                folder.itemCount,
                                            ),
                                            style = FirefoxTheme.typography.caption,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    if (isSelected) {
                                        Icon(
                                            painter = painterResource(iconsR.drawable.mozac_ic_checkmark_16),
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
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
            TextButton(
                onClick = {
                    val chosenFolder = folders.firstOrNull { it.guid == selectedGuid }
                    onSave(
                        widget.copy(
                            title = title.trim().ifEmpty { chosenFolder?.title ?: widget.title },
                            folderGuid = selectedGuid,
                            accentHex = accentHex,
                        ),
                    )
                    onDismiss()
                },
            ) {
                Text(stringResource(R.string.home_dashboard_save))
            }
        },
    )
}

@Composable
internal fun ImportDashboardDialog(
    onDismiss: () -> Unit,
    onMerge: () -> Unit,
    onReplace: () -> Unit,
) {
    AlertDialog(
        shape = RoundedCornerShape(16.dp),
        containerColor = MaterialTheme.colorScheme.surfaceBright,
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.home_dashboard_import_title),
                style = FirefoxTheme.typography.headline6,
            )
        },
        text = {
            Text(
                text = stringResource(R.string.home_dashboard_import_message),
                style = FirefoxTheme.typography.body2,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.home_dashboard_cancel))
                }
                TextButton(onClick = onReplace) {
                    Text(
                        text = stringResource(R.string.home_dashboard_import_replace),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onMerge) {
                Text(stringResource(R.string.home_dashboard_import_merge))
            }
        },
    )
}
