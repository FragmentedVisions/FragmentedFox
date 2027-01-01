/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.home.dashboard

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext
import mozilla.components.compose.base.snackbar.displaySnackbar
import mozilla.components.concept.storage.BookmarkNodeType
import mozilla.components.concept.storage.BookmarksStorage
import org.mozilla.fenix.R
import org.mozilla.fenix.compose.Favicon
import org.mozilla.fenix.theme.FirefoxTheme
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import mozilla.components.ui.icons.R as iconsR

private const val APPS_PER_ROW = 4
private const val LIVE_SPORTS_POLL_MS = 60_000L
private const val MINUTE_MS = 60_000L
private const val MAX_BOOKMARK_FOLDER_ITEMS = 6
private const val BACKUP_FILE_NAME = "fragmentedfox-dashboard-backup.json"

/**
 * Personal browser home dashboard with a phone-style pinned apps grid and live native widgets.
 */
@Composable
internal fun HomeDashboardSection(
    storage: HomeDashboardStorage,
    fetcher: HomeWidgetFetcher,
    bookmarksStorage: BookmarksStorage,
    snackbarHostState: SnackbarHostState,
    onOpenUrl: (url: String, reuseExistingTab: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val config by storage.config.collectAsState()
    val widgetStates = remember { mutableStateMapOf<String, WidgetLoadState<Any>>() }
    var forceRefreshGeneration by remember { mutableIntStateOf(0) }
    var lastForceRefreshGeneration by remember { mutableIntStateOf(0) }
    var resumeRefreshGeneration by remember { mutableIntStateOf(0) }
    var hasSeenResume by remember { mutableStateOf(false) }
    var isRefreshing by remember { mutableStateOf(false) }
    var lastUpdatedMs by remember { mutableLongStateOf(0L) }
    var clockTickMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val scope = rememberCoroutineScope()

    var showAppDialog by remember { mutableStateOf(false) }
    var editingApp by remember { mutableStateOf<PinnedApp?>(null) }

    var showWidgetDialog by remember { mutableStateOf(false) }
    var initialWidgetTab by remember { mutableStateOf(AddWidgetTab.SPORTS) }
    var editingNote by remember { mutableStateOf<HomeWidget.QuickNote?>(null) }
    var editingCountdown by remember { mutableStateOf<HomeWidget.Countdown?>(null) }
    var editingChecklist by remember { mutableStateOf<HomeWidget.Checklist?>(null) }
    var editingWorldClock by remember { mutableStateOf<HomeWidget.WorldClock?>(null) }
    var editingBookmarkFolder by remember { mutableStateOf<HomeWidget.BookmarkFolder?>(null) }
    var pendingImportJson by remember { mutableStateOf<String?>(null) }

    val errorFallbackText = stringResource(R.string.home_dashboard_widget_load_error)
    val undoLabel = stringResource(R.string.home_dashboard_undo)
    val widgetRemovedMsg = stringResource(R.string.home_dashboard_widget_removed)
    val appLimitReachedMsg = stringResource(
        R.string.home_dashboard_app_limit_reached,
        HomeDashboardStorage.MAX_PINNED_APPS,
    )
    val appDuplicateMsg = stringResource(R.string.home_dashboard_app_duplicate_url)
    val widgetLimitReachedMsg = stringResource(
        R.string.home_dashboard_widget_limit_reached,
        HomeDashboardStorage.MAX_WIDGETS,
    )
    val widgetDuplicateMsg = stringResource(R.string.home_dashboard_widget_duplicate)
    val exportSuccessMsg = stringResource(R.string.home_dashboard_export_success)
    val exportErrorMsg = stringResource(R.string.home_dashboard_export_error)
    val importErrorMsg = stringResource(R.string.home_dashboard_import_error)
    val importTooLargeMsg = stringResource(R.string.home_dashboard_import_too_large)

    val showMessage: (String) -> Unit = { message ->
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.displaySnackbar(message = message)
        }
    }

    val handleWidgetAddResult: (WidgetAddResult) -> Unit = { result ->
        when (result) {
            WidgetAddResult.ADDED -> Unit
            WidgetAddResult.DUPLICATE -> showMessage(widgetDuplicateMsg)
            WidgetAddResult.LIMIT_REACHED -> showMessage(widgetLimitReachedMsg)
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                try {
                    val json = storage.exportToJson()
                    context.contentResolver.openOutputStream(uri)?.use { stream ->
                        stream.write(json.toByteArray(Charsets.UTF_8))
                        stream.flush()
                    } != null
                } catch (_: IOException) {
                    false
                } catch (_: SecurityException) {
                    false
                }
            }
            showMessage(if (ok) exportSuccessMsg else exportErrorMsg)
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val readOutcome = withContext(Dispatchers.IO) {
                try {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        val out = ByteArrayOutputStream()
                        val buffer = ByteArray(8 * 1024)
                        val maxAllowed = HomeDashboardStorage.MAX_IMPORT_BYTES + 1
                        var total = 0
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            total += read
                            if (total >= maxAllowed) {
                                return@withContext ImportReadOutcome.TooLarge
                            }
                            out.write(buffer, 0, read)
                        }
                        ImportReadOutcome.Success(out.toString(Charsets.UTF_8.name()))
                    } ?: ImportReadOutcome.Error
                } catch (_: IOException) {
                    ImportReadOutcome.Error
                } catch (_: SecurityException) {
                    ImportReadOutcome.Error
                }
            }
            when (readOutcome) {
                is ImportReadOutcome.Success -> pendingImportJson = readOutcome.rawJson
                ImportReadOutcome.TooLarge -> showMessage(importTooLargeMsg)
                ImportReadOutcome.Error -> showMessage(importErrorMsg)
            }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    var isResumed by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    isResumed = true
                    if (hasSeenResume) {
                        resumeRefreshGeneration++
                    } else {
                        hasSeenResume = true
                    }
                }
                Lifecycle.Event.ON_PAUSE -> isResumed = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    suspend fun fetchSingleWidget(widget: HomeWidget, forceRefresh: Boolean) {
        if (widgetStates[widget.id] !is WidgetLoadState.Ready &&
            (widget is HomeWidget.SportsTeam || widget is HomeWidget.Weather || widget is HomeWidget.RssFeed)
        ) {
            widgetStates[widget.id] = WidgetLoadState.Loading
        }
        val result: Result<LiveFetchResult<out Any>> = when (widget) {
            is HomeWidget.SportsTeam -> fetcher.fetchSportsTeamLiveData(widget, forceRefresh)
            is HomeWidget.Weather -> fetcher.fetchWeatherLiveData(widget, forceRefresh)
            is HomeWidget.RssFeed -> fetcher.fetchRssFeedLiveData(widget, forceRefresh)
            is HomeWidget.QuickNote,
            is HomeWidget.Countdown,
            is HomeWidget.Checklist,
            is HomeWidget.WorldClock,
            is HomeWidget.BookmarkFolder,
            -> return
        }
        result.onSuccess { live ->
            widgetStates[widget.id] = WidgetLoadState.Ready(live.data, live.fetchedAtMs)
            lastUpdatedMs = maxOf(lastUpdatedMs, live.fetchedAtMs)
            clockTickMs = System.currentTimeMillis()
        }.onFailure {
            if (widgetStates[widget.id] !is WidgetLoadState.Ready) {
                widgetStates[widget.id] = WidgetLoadState.Error(errorFallbackText)
            }
        }
    }

    val networkWidgets = remember(config.widgets) {
        config.widgets.filter {
            it is HomeWidget.SportsTeam || it is HomeWidget.Weather || it is HomeWidget.RssFeed
        }
    }

    LaunchedEffect(networkWidgets, forceRefreshGeneration, resumeRefreshGeneration) {
        val activeIds = networkWidgets.map { it.id }.toSet()
        widgetStates.keys.filterNot { it in activeIds }.forEach { widgetStates.remove(it) }
        val force = forceRefreshGeneration != lastForceRefreshGeneration
        lastForceRefreshGeneration = forceRefreshGeneration
        if (networkWidgets.isEmpty()) return@LaunchedEffect

        isRefreshing = true
        try {
            supervisorScope {
                networkWidgets.map { widget ->
                    async { fetchSingleWidget(widget, forceRefresh = force) }
                }.awaitAll()
            }
        } finally {
            isRefreshing = false
        }
    }

    val hasLiveSportsGame = config.widgets.any { widget ->
        widget is HomeWidget.SportsTeam &&
            ((widgetStates[widget.id] as? WidgetLoadState.Ready<*>)?.data as? SportsTeamLiveData)?.gameState ==
            SportsGameState.LIVE
    }

    // Auto-refresh live games every 60s only while Home is visibly resumed.
    LaunchedEffect(isResumed, hasLiveSportsGame, config.widgets) {
        while (isResumed && hasLiveSportsGame) {
            delay(LIVE_SPORTS_POLL_MS)
            val liveWidgets = config.widgets.filterIsInstance<HomeWidget.SportsTeam>().filter { widget ->
                ((widgetStates[widget.id] as? WidgetLoadState.Ready<*>)?.data as? SportsTeamLiveData)?.gameState ==
                    SportsGameState.LIVE
            }
            if (liveWidgets.isNotEmpty()) {
                supervisorScope {
                    liveWidgets.map { widget ->
                        async { fetchSingleWidget(widget, forceRefresh = true) }
                    }.awaitAll()
                }
            }
        }
    }

    // Refresh the relative "Updated Xm ago" text while Home is visible.
    LaunchedEffect(isResumed, lastUpdatedMs) {
        while (isResumed && lastUpdatedMs > 0L) {
            delay(MINUTE_MS)
            clockTickMs = System.currentTimeMillis()
        }
    }

    val removeAppWithUndo: (PinnedApp) -> Unit = { app ->
        val index = config.pinnedApps.indexOfFirst { it.id == app.id }
        val removedMsg = context.getString(R.string.home_dashboard_app_removed, app.title)
        storage.removeApp(app.id)
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.displaySnackbar(
                message = removedMsg,
                actionLabel = undoLabel,
                onActionPerformed = {
                    storage.restoreAppAt(app, index.coerceAtLeast(0))
                },
            )
        }
    }

    val removeWidgetWithUndo: (HomeWidget) -> Unit = { widget ->
        val index = config.widgets.indexOfFirst { it.id == widget.id }
        storage.removeWidget(widget.id)
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.displaySnackbar(
                message = widgetRemovedMsg,
                actionLabel = undoLabel,
                onActionPerformed = {
                    storage.restoreWidgetAt(widget, index.coerceAtLeast(0))
                },
            )
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    ) {
        Spacer(Modifier.height(18.dp))

        PinnedAppsHeader(
            onAddClick = {
                editingApp = null
                showAppDialog = true
            },
        )
        Spacer(Modifier.height(12.dp))

        if (config.pinnedApps.isEmpty()) {
            EmptyPinnedAppsCard(
                onAddClick = {
                    editingApp = null
                    showAppDialog = true
                },
            )
        } else {
            PinnedAppsGrid(
                apps = config.pinnedApps,
                onOpenApp = { app -> onOpenUrl(app.url, true) },
                onAddClick = {
                    editingApp = null
                    showAppDialog = true
                },
                onEditApp = { app ->
                    editingApp = app
                    showAppDialog = true
                },
                onMoveLeft = { app -> storage.moveApp(app.id, -1) },
                onMoveRight = { app -> storage.moveApp(app.id, 1) },
                onRemoveApp = removeAppWithUndo,
            )
        }

        Spacer(Modifier.height(26.dp))

        val baseUpdatedLabel = if (lastUpdatedMs > 0L && networkWidgets.isNotEmpty()) {
            val mins = ((clockTickMs - lastUpdatedMs) / MINUTE_MS).toInt()
            if (mins <= 0) {
                stringResource(R.string.home_dashboard_updated_just_now)
            } else {
                stringResource(R.string.home_dashboard_updated_minutes_ago, mins)
            }
        } else {
            null
        }
        val updatedLabel = when {
            baseUpdatedLabel != null && hasLiveSportsGame ->
                "$baseUpdatedLabel - ${stringResource(R.string.home_dashboard_sports_live_auto)}"
            hasLiveSportsGame -> stringResource(R.string.home_dashboard_sports_live_auto)
            else -> baseUpdatedLabel
        }

        WidgetsHeader(
            hasNetworkWidgets = networkWidgets.isNotEmpty(),
            isRefreshing = isRefreshing,
            updatedLabel = updatedLabel,
            onRefreshAll = {
                if (!isRefreshing) forceRefreshGeneration++
            },
            onExportClick = { exportLauncher.launch(BACKUP_FILE_NAME) },
            onImportClick = { importLauncher.launch(arrayOf("application/json", "text/plain")) },
            onAddClick = {
                initialWidgetTab = AddWidgetTab.SPORTS
                showWidgetDialog = true
            },
        )
        Spacer(Modifier.height(12.dp))

        if (config.widgets.isEmpty()) {
            EmptyWidgetsCard(
                onQuickAdd = { tab ->
                    initialWidgetTab = tab
                    showWidgetDialog = true
                },
            )
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                config.widgets.forEachIndexed { index, widget ->
                    key(widget.id) {
                        val state = widgetStates[widget.id] ?: WidgetLoadState.Loading
                        val canMoveUp = index > 0
                        val canMoveDown = index < config.widgets.lastIndex
                        val onRefreshOne: () -> Unit = {
                            scope.launch { fetchSingleWidget(widget, forceRefresh = true) }
                        }
                        val onRemoveThis: () -> Unit = { removeWidgetWithUndo(widget) }
                        when (widget) {
                            is HomeWidget.SportsTeam -> SportsTeamWidgetCard(
                                widget = widget,
                                state = state,
                                canMoveUp = canMoveUp,
                                canMoveDown = canMoveDown,
                                onOpenUrl = { url -> onOpenUrl(url, true) },
                                onRefresh = onRefreshOne,
                                onMoveUp = { storage.moveWidget(widget.id, -1) },
                                onMoveDown = { storage.moveWidget(widget.id, 1) },
                                onRemove = onRemoveThis,
                            )

                            is HomeWidget.Weather -> WeatherWidgetCard(
                                widget = widget,
                                state = state,
                                canMoveUp = canMoveUp,
                                canMoveDown = canMoveDown,
                                onOpenUrl = { url -> onOpenUrl(url, true) },
                                onRefresh = onRefreshOne,
                                onToggleUnit = {
                                    val toggled = widget.copy(useCelsius = !widget.useCelsius)
                                    storage.updateWidget(toggled)
                                    widgetStates[widget.id] = WidgetLoadState.Loading
                                },
                                onMoveUp = { storage.moveWidget(widget.id, -1) },
                                onMoveDown = { storage.moveWidget(widget.id, 1) },
                                onRemove = onRemoveThis,
                            )

                            is HomeWidget.RssFeed -> RssFeedWidgetCard(
                                widget = widget,
                                state = state,
                                canMoveUp = canMoveUp,
                                canMoveDown = canMoveDown,
                                onOpenUrl = { url -> onOpenUrl(url, false) },
                                onRefresh = onRefreshOne,
                                onMoveUp = { storage.moveWidget(widget.id, -1) },
                                onMoveDown = { storage.moveWidget(widget.id, 1) },
                                onRemove = onRemoveThis,
                            )

                            is HomeWidget.QuickNote -> QuickNoteWidgetCard(
                                widget = widget,
                                canMoveUp = canMoveUp,
                                canMoveDown = canMoveDown,
                                onEdit = { editingNote = widget },
                                onMoveUp = { storage.moveWidget(widget.id, -1) },
                                onMoveDown = { storage.moveWidget(widget.id, 1) },
                                onRemove = onRemoveThis,
                            )

                            is HomeWidget.Countdown -> CountdownWidgetCard(
                                widget = widget,
                                isResumed = isResumed,
                                canMoveUp = canMoveUp,
                                canMoveDown = canMoveDown,
                                onEdit = { editingCountdown = widget },
                                onMoveUp = { storage.moveWidget(widget.id, -1) },
                                onMoveDown = { storage.moveWidget(widget.id, 1) },
                                onRemove = onRemoveThis,
                            )

                            is HomeWidget.Checklist -> ChecklistWidgetCard(
                                widget = widget,
                                canMoveUp = canMoveUp,
                                canMoveDown = canMoveDown,
                                onToggleItem = { itemId, checked ->
                                    val updatedItems = widget.items.map {
                                        if (it.id == itemId) it.copy(checked = checked) else it
                                    }
                                    storage.updateWidget(widget.copy(items = updatedItems))
                                },
                                onClearCompleted = {
                                    storage.updateWidget(
                                        widget.copy(items = widget.items.filterNot { it.checked }),
                                    )
                                },
                                onEdit = { editingChecklist = widget },
                                onMoveUp = { storage.moveWidget(widget.id, -1) },
                                onMoveDown = { storage.moveWidget(widget.id, 1) },
                                onRemove = onRemoveThis,
                            )

                            is HomeWidget.WorldClock -> WorldClockWidgetCard(
                                widget = widget,
                                isResumed = isResumed,
                                canMoveUp = canMoveUp,
                                canMoveDown = canMoveDown,
                                onToggle24Hour = {
                                    storage.updateWidget(widget.copy(use24Hour = !widget.use24Hour))
                                },
                                onEdit = { editingWorldClock = widget },
                                onMoveUp = { storage.moveWidget(widget.id, -1) },
                                onMoveDown = { storage.moveWidget(widget.id, 1) },
                                onRemove = onRemoveThis,
                            )

                            is HomeWidget.BookmarkFolder -> BookmarkFolderWidgetCard(
                                widget = widget,
                                bookmarksStorage = bookmarksStorage,
                                isResumed = isResumed,
                                canMoveUp = canMoveUp,
                                canMoveDown = canMoveDown,
                                onOpenUrl = { url -> onOpenUrl(url, true) },
                                onEdit = { editingBookmarkFolder = widget },
                                onMoveUp = { storage.moveWidget(widget.id, -1) },
                                onMoveDown = { storage.moveWidget(widget.id, 1) },
                                onRemove = onRemoveThis,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAppDialog) {
        AddOrEditPinnedAppDialog(
            editingApp = editingApp,
            bookmarksStorage = bookmarksStorage,
            onDismiss = {
                showAppDialog = false
                editingApp = null
            },
            onSaveManual = { title, url, accentHex ->
                val current = editingApp
                if (current != null) {
                    storage.updateAppResult(current.id, title, url, accentHex)
                } else {
                    storage.pinAppResult(title, url, accentHex)
                }
            },
            onSelectBookmark = { title, url ->
                when (storage.pinAppResult(title, url)) {
                    AppSaveResult.SAVED -> Unit
                    AppSaveResult.LIMIT_REACHED -> showMessage(appLimitReachedMsg)
                    AppSaveResult.DUPLICATE -> showMessage(appDuplicateMsg)
                    AppSaveResult.INVALID_URL -> Unit
                }
                showAppDialog = false
                editingApp = null
            },
        )
    }

    if (showWidgetDialog) {
        AddWidgetDialog(
            initialTab = initialWidgetTab,
            fetcher = fetcher,
            bookmarksStorage = bookmarksStorage,
            onDismiss = { showWidgetDialog = false },
            onAddWidget = { widget ->
                handleWidgetAddResult(storage.addWidgetResult(widget))
            },
        )
    }

    editingNote?.let { note ->
        EditQuickNoteDialog(
            note = note,
            onDismiss = { editingNote = null },
            onSave = { updated -> storage.updateWidget(updated) },
        )
    }

    editingCountdown?.let { countdown ->
        EditCountdownDialog(
            countdown = countdown,
            onDismiss = { editingCountdown = null },
            onSave = { updated -> storage.updateWidget(updated) },
        )
    }

    editingChecklist?.let { checklist ->
        EditChecklistDialog(
            checklist = checklist,
            onDismiss = { editingChecklist = null },
            onSave = { updated -> storage.updateWidget(updated) },
        )
    }

    editingWorldClock?.let { worldClock ->
        EditWorldClockDialog(
            worldClock = worldClock,
            onDismiss = { editingWorldClock = null },
            onSave = { updated -> storage.updateWidget(updated) },
        )
    }

    editingBookmarkFolder?.let { folderWidget ->
        EditBookmarkFolderDialog(
            widget = folderWidget,
            bookmarksStorage = bookmarksStorage,
            onDismiss = { editingBookmarkFolder = null },
            onSave = { updated -> storage.updateWidget(updated) },
        )
    }

    pendingImportJson?.let { rawJson ->
        val runImport: (Boolean) -> Unit = { replace ->
            pendingImportJson = null
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    storage.importFromJson(rawJson, replace = replace)
                }
                if (result.success) {
                    showMessage(
                        context.getString(
                            R.string.home_dashboard_import_success,
                            result.appsImported,
                            result.widgetsImported,
                        ),
                    )
                } else {
                    showMessage(importErrorMsg)
                }
            }
        }
        ImportDashboardDialog(
            onDismiss = { pendingImportJson = null },
            onMerge = { runImport(false) },
            onReplace = { runImport(true) },
        )
    }
}

private sealed class ImportReadOutcome {
    data class Success(val rawJson: String) : ImportReadOutcome()
    data object TooLarge : ImportReadOutcome()
    data object Error : ImportReadOutcome()
}

@Composable
private fun PinnedAppsHeader(
    onAddClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.home_dashboard_pinned_apps_title),
            style = FirefoxTheme.typography.headline7,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        IconButton(
            onClick = onAddClick,
            modifier = Modifier.size(36.dp),
        ) {
            Icon(
                painter = painterResource(iconsR.drawable.mozac_ic_plus_24),
                contentDescription = stringResource(R.string.home_dashboard_add_app_title),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun EmptyPinnedAppsCard(
    onAddClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onAddClick),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceBright,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(iconsR.drawable.mozac_ic_plus_24),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.home_dashboard_add_app_title),
                    style = FirefoxTheme.typography.body2,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.home_dashboard_empty_apps_subtitle),
                    style = FirefoxTheme.typography.caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun PinnedAppsGrid(
    apps: List<PinnedApp>,
    onOpenApp: (PinnedApp) -> Unit,
    onAddClick: () -> Unit,
    onEditApp: (PinnedApp) -> Unit,
    onMoveLeft: (PinnedApp) -> Unit,
    onMoveRight: (PinnedApp) -> Unit,
    onRemoveApp: (PinnedApp) -> Unit,
) {
    val gridItems: List<PinnedApp?> = apps + null
    val rows = gridItems.chunked(APPS_PER_ROW)

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        rows.forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                rowItems.forEach { app ->
                    if (app != null) {
                        key(app.id) {
                            val index = apps.indexOf(app)
                            PinnedAppTile(
                                app = app,
                                canMoveLeft = index > 0,
                                canMoveRight = index < apps.lastIndex,
                                onClick = { onOpenApp(app) },
                                onEdit = { onEditApp(app) },
                                onMoveLeft = { onMoveLeft(app) },
                                onMoveRight = { onMoveRight(app) },
                                onRemove = { onRemoveApp(app) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    } else {
                        AddPinnedAppTile(
                            onClick = onAddClick,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                repeat(APPS_PER_ROW - rowItems.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PinnedAppTile(
    app: PinnedApp,
    canMoveLeft: Boolean,
    canMoveRight: Boolean,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onMoveLeft: () -> Unit,
    onMoveRight: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val customTint = parseAccentColor(app.accentHex)
    val tileBg = customTint?.copy(alpha = 0.2f) ?: MaterialTheme.colorScheme.surfaceBright
    val tileBorder = customTint?.copy(alpha = 0.7f)
        ?: MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)

    Box(modifier = modifier, contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = { menuExpanded = true },
                )
                .padding(vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(tileBg)
                    .border(
                        width = if (customTint != null) 1.dp else 0.5.dp,
                        color = tileBorder,
                        shape = RoundedCornerShape(16.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Favicon(
                    url = app.url,
                    size = 32.dp,
                    shape = RoundedCornerShape(8.dp),
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = app.title,
                style = FirefoxTheme.typography.caption,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 2.dp),
            )
        }

        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
        ) {
            if (canMoveLeft) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.home_dashboard_move_left)) },
                    onClick = {
                        menuExpanded = false
                        onMoveLeft()
                    },
                )
            }
            if (canMoveRight) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.home_dashboard_move_right)) },
                    onClick = {
                        menuExpanded = false
                        onMoveRight()
                    },
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.home_dashboard_edit)) },
                onClick = {
                    menuExpanded = false
                    onEdit()
                },
            )
            DropdownMenuItem(
                text = {
                    Text(
                        text = stringResource(R.string.home_dashboard_remove),
                        color = MaterialTheme.colorScheme.error,
                    )
                },
                onClick = {
                    menuExpanded = false
                    onRemove()
                },
            )
        }
    }
}

@Composable
private fun AddPinnedAppTile(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.45f))
                .border(
                    width = 0.75.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(16.dp),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(iconsR.drawable.mozac_ic_plus_24),
                contentDescription = stringResource(R.string.home_dashboard_add_app_title),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.home_dashboard_add),
            style = FirefoxTheme.typography.caption,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun WidgetsHeader(
    hasNetworkWidgets: Boolean,
    isRefreshing: Boolean,
    updatedLabel: String?,
    onRefreshAll: () -> Unit,
    onExportClick: () -> Unit,
    onImportClick: () -> Unit,
    onAddClick: () -> Unit,
) {
    var overflowExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.home_dashboard_widgets_title),
                style = FirefoxTheme.typography.headline7,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (updatedLabel != null) {
                Text(
                    text = updatedLabel,
                    style = FirefoxTheme.typography.caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (hasNetworkWidgets) {
            IconButton(
                onClick = onRefreshAll,
                enabled = !isRefreshing,
                modifier = Modifier.size(36.dp),
            ) {
                if (isRefreshing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                    )
                } else {
                    Icon(
                        painter = painterResource(iconsR.drawable.mozac_ic_arrow_clockwise_24),
                        contentDescription = stringResource(R.string.home_dashboard_refresh),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
        Box {
            IconButton(
                onClick = { overflowExpanded = true },
                modifier = Modifier.size(36.dp),
            ) {
                Icon(
                    painter = painterResource(iconsR.drawable.mozac_ic_ellipsis_vertical_24),
                    contentDescription = stringResource(R.string.home_dashboard_widget_options),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
            DropdownMenu(
                expanded = overflowExpanded,
                onDismissRequest = { overflowExpanded = false },
            ) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.home_dashboard_export)) },
                    onClick = {
                        overflowExpanded = false
                        onExportClick()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.home_dashboard_import)) },
                    onClick = {
                        overflowExpanded = false
                        onImportClick()
                    },
                )
            }
        }
        Spacer(Modifier.width(4.dp))
        DashboardPill(
            label = "+ ${stringResource(R.string.home_dashboard_add)}",
            selected = false,
            onClick = onAddClick,
        )
    }
}

@Composable
private fun EmptyWidgetsCard(
    onQuickAdd: (AddWidgetTab) -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceBright,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = stringResource(R.string.home_dashboard_empty_widgets_subtitle),
                style = FirefoxTheme.typography.body2,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DashboardPill(
                    label = stringResource(R.string.home_dashboard_widget_sports),
                    selected = false,
                    onClick = { onQuickAdd(AddWidgetTab.SPORTS) },
                )
                DashboardPill(
                    label = stringResource(R.string.home_dashboard_widget_weather),
                    selected = false,
                    onClick = { onQuickAdd(AddWidgetTab.WEATHER) },
                )
                DashboardPill(
                    label = stringResource(R.string.home_dashboard_widget_rss),
                    selected = false,
                    onClick = { onQuickAdd(AddWidgetTab.RSS) },
                )
                DashboardPill(
                    label = stringResource(R.string.home_dashboard_widget_note),
                    selected = false,
                    onClick = { onQuickAdd(AddWidgetTab.NOTE) },
                )
                DashboardPill(
                    label = stringResource(R.string.home_dashboard_widget_countdown),
                    selected = false,
                    onClick = { onQuickAdd(AddWidgetTab.COUNTDOWN) },
                )
                DashboardPill(
                    label = stringResource(R.string.home_dashboard_widget_checklist),
                    selected = false,
                    onClick = { onQuickAdd(AddWidgetTab.CHECKLIST) },
                )
                DashboardPill(
                    label = stringResource(R.string.home_dashboard_widget_world_clock),
                    selected = false,
                    onClick = { onQuickAdd(AddWidgetTab.WORLD_CLOCK) },
                )
                DashboardPill(
                    label = stringResource(R.string.home_dashboard_widget_bookmark_folder),
                    selected = false,
                    onClick = { onQuickAdd(AddWidgetTab.BOOKMARK_FOLDER) },
                )
            }
        }
    }
}

@Composable
private fun WidgetCardShell(
    title: String,
    subtitle: String?,
    accentColor: Color,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    extraMenuActions: List<Pair<String, () -> Unit>> = emptyList(),
    onCardClick: (() -> Unit)?,
    onRefresh: (() -> Unit)?,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit,
    content: @Composable () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .let { mod -> if (onCardClick != null) mod.clickable(onClick = onCardClick) else mod },
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceBright,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
    ) {
        Column(modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 4.dp, height = 18.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(accentColor),
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = FirefoxTheme.typography.body2,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = FirefoxTheme.typography.caption,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            painter = painterResource(iconsR.drawable.mozac_ic_ellipsis_vertical_24),
                            contentDescription = stringResource(R.string.home_dashboard_widget_options),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        if (onRefresh != null) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.home_dashboard_refresh)) },
                                onClick = {
                                    menuExpanded = false
                                    onRefresh()
                                },
                            )
                        }
                        extraMenuActions.forEach { (label, action) ->
                            DropdownMenuItem(
                                text = { Text(label) },
                                onClick = {
                                    menuExpanded = false
                                    action()
                                },
                            )
                        }
                        if (canMoveUp) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.home_dashboard_move_up)) },
                                onClick = {
                                    menuExpanded = false
                                    onMoveUp()
                                },
                            )
                        }
                        if (canMoveDown) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.home_dashboard_move_down)) },
                                onClick = {
                                    menuExpanded = false
                                    onMoveDown()
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = stringResource(R.string.home_dashboard_remove),
                                    color = MaterialTheme.colorScheme.error,
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onRemove()
                            },
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 8.dp),
            ) {
                content()
            }
        }
    }
}

@Composable
private fun SportsTeamWidgetCard(
    widget: HomeWidget.SportsTeam,
    state: WidgetLoadState<Any>,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onOpenUrl: (String) -> Unit,
    onRefresh: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit,
) {
    val league = SportsLeague.fromId(widget.leagueId)
    val liveData = (state as? WidgetLoadState.Ready<*>)?.data as? SportsTeamLiveData
    val accent = parseAccentColor(liveData?.accentHex ?: widget.accentHex) ?: MaterialTheme.colorScheme.primary
    val subtitle = buildString {
        append(league?.label ?: widget.leagueId.uppercase())
        liveData?.record?.takeIf { it.isNotBlank() }?.let { record ->
            append("  -  ")
            append(record)
        }
    }

    WidgetCardShell(
        title = liveData?.teamName ?: widget.teamName,
        subtitle = subtitle,
        accentColor = accent,
        canMoveUp = canMoveUp,
        canMoveDown = canMoveDown,
        onCardClick = {
            onOpenUrl(liveData?.gameUrl ?: league?.webUrl ?: "https://www.espn.com/")
        },
        onRefresh = onRefresh,
        onMoveUp = onMoveUp,
        onMoveDown = onMoveDown,
        onRemove = onRemove,
    ) {
        when (state) {
            is WidgetLoadState.Loading -> WidgetLoadingRow()
            is WidgetLoadState.Error -> WidgetErrorRow(state.message, onRefresh)
            is WidgetLoadState.Ready<*> -> {
                if (liveData == null) {
                    WidgetLoadingRow()
                } else if (liveData.gameState == SportsGameState.IDLE) {
                    Text(
                        text = stringResource(R.string.home_dashboard_sports_no_game),
                        style = FirefoxTheme.typography.body2,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    val badgeLabel = when (liveData.gameState) {
                        SportsGameState.LIVE -> stringResource(R.string.home_dashboard_sports_live)
                        SportsGameState.FINAL -> stringResource(R.string.home_dashboard_sports_final)
                        else -> liveData.statusText
                    }
                    val badgeColor = when (liveData.gameState) {
                        SportsGameState.LIVE -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (liveData.gameState == SportsGameState.LIVE) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary),
                            )
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(
                            text = badgeLabel,
                            style = FirefoxTheme.typography.caption,
                            fontWeight = FontWeight.SemiBold,
                            color = badgeColor,
                        )
                        if (liveData.gameState == SportsGameState.LIVE && liveData.statusText.isNotBlank()) {
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = liveData.statusText,
                                style = FirefoxTheme.typography.caption,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Spacer(Modifier.height(8.dp))

                    val teamScoreText = liveData.teamScore
                    val oppScoreText = liveData.opponentScore
                    if (!teamScoreText.isNullOrBlank() && !oppScoreText.isNullOrBlank()) {
                        val teamNum = teamScoreText.toIntOrNull()
                        val oppNum = oppScoreText.toIntOrNull()
                        val teamLeading = teamNum != null && oppNum != null && teamNum > oppNum
                        val oppLeading = teamNum != null && oppNum != null && oppNum > teamNum
                        val teamColor = if (!oppLeading) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        val oppColor = if (oppLeading) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = liveData.abbreviation,
                                    style = FirefoxTheme.typography.headline6,
                                    fontWeight = FontWeight.Bold,
                                    color = teamColor,
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = teamScoreText,
                                    fontSize = 24.sp,
                                    fontWeight = if (teamLeading) FontWeight.ExtraBold else FontWeight.SemiBold,
                                    color = teamColor,
                                )
                            }
                            Text(
                                text = "-",
                                style = FirefoxTheme.typography.headline6,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = oppScoreText,
                                    fontSize = 24.sp,
                                    fontWeight = if (oppLeading) FontWeight.ExtraBold else FontWeight.SemiBold,
                                    color = oppColor,
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = liveData.opponentAbbrev.ifBlank { liveData.opponentName },
                                    style = FirefoxTheme.typography.headline6,
                                    fontWeight = if (oppLeading) FontWeight.Bold else FontWeight.SemiBold,
                                    color = oppColor,
                                )
                            }
                        }
                    } else {
                        val prefix = if (liveData.isHome) "vs" else "@"
                        Text(
                            text = "${liveData.abbreviation} $prefix ${liveData.opponentName.ifBlank { liveData.opponentAbbrev }}",
                            style = FirefoxTheme.typography.headline6,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WeatherWidgetCard(
    widget: HomeWidget.Weather,
    state: WidgetLoadState<Any>,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onOpenUrl: (String) -> Unit,
    onRefresh: () -> Unit,
    onToggleUnit: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit,
) {
    val liveData = (state as? WidgetLoadState.Ready<*>)?.data as? WeatherLiveData
    val unitSuffix = if (widget.useCelsius) "C" else "F"
    val windUnit = if (widget.useCelsius) "km/h" else "mph"
    val toggleLabel = if (widget.useCelsius) {
        stringResource(R.string.home_dashboard_weather_switch_f)
    } else {
        stringResource(R.string.home_dashboard_weather_switch_c)
    }

    WidgetCardShell(
        title = widget.cityName,
        subtitle = widget.region.takeIf { it.isNotBlank() },
        accentColor = MaterialTheme.colorScheme.tertiary,
        canMoveUp = canMoveUp,
        canMoveDown = canMoveDown,
        extraMenuActions = listOf(toggleLabel to onToggleUnit),
        onCardClick = {
            val query = listOf(widget.cityName, widget.region)
                .filter { it.isNotBlank() }
                .joinToString(", ")
            onOpenUrl("https://duckduckgo.com/?q=weather+${Uri.encode(query)}")
        },
        onRefresh = onRefresh,
        onMoveUp = onMoveUp,
        onMoveDown = onMoveDown,
        onRemove = onRemove,
    ) {
        when (state) {
            is WidgetLoadState.Loading -> WidgetLoadingRow()
            is WidgetLoadState.Error -> WidgetErrorRow(state.message, onRefresh)
            is WidgetLoadState.Ready<*> -> {
                if (liveData == null) {
                    WidgetLoadingRow()
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${liveData.temperature}°$unitSuffix",
                            fontSize = 32.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(HomeWidgetFetcher.weatherCodeLabelRes(liveData.weatherCode)),
                                style = FirefoxTheme.typography.body2,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(
                                    R.string.home_dashboard_weather_hilo_wind,
                                    liveData.highTemp,
                                    liveData.lowTemp,
                                    liveData.feelsLike,
                                    liveData.windSpeed,
                                    windUnit,
                                ),
                                style = FirefoxTheme.typography.caption,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    if (liveData.forecast.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            liveData.forecast.forEach { day ->
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = day.dayLabel,
                                        style = FirefoxTheme.typography.caption,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = "${day.maxTemp}° / ${day.minTemp}°",
                                        style = FirefoxTheme.typography.caption,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RssFeedWidgetCard(
    widget: HomeWidget.RssFeed,
    state: WidgetLoadState<Any>,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onOpenUrl: (String) -> Unit,
    onRefresh: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit,
) {
    val liveData = (state as? WidgetLoadState.Ready<*>)?.data as? RssFeedLiveData
    val targetSite = liveData?.siteUrl?.takeIf { it.isNotBlank() } ?: widget.siteUrl.takeIf { it.isNotBlank() }

    WidgetCardShell(
        title = widget.title.ifBlank { liveData?.feedTitle.orEmpty() },
        subtitle = targetSite?.let { Uri.parse(it).host?.removePrefix("www.") },
        accentColor = MaterialTheme.colorScheme.secondary,
        canMoveUp = canMoveUp,
        canMoveDown = canMoveDown,
        onCardClick = targetSite?.let { url -> { onOpenUrl(url) } },
        onRefresh = onRefresh,
        onMoveUp = onMoveUp,
        onMoveDown = onMoveDown,
        onRemove = onRemove,
    ) {
        when (state) {
            is WidgetLoadState.Loading -> WidgetLoadingRow()
            is WidgetLoadState.Error -> WidgetErrorRow(state.message, onRefresh)
            is WidgetLoadState.Ready<*> -> {
                val articles = liveData?.articles.orEmpty()
                if (articles.isEmpty()) {
                    Text(
                        text = stringResource(R.string.home_dashboard_rss_empty),
                        style = FirefoxTheme.typography.body2,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        articles.forEachIndexed { index, article ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onOpenUrl(article.link) }
                                    .padding(vertical = 6.dp),
                            ) {
                                Text(
                                    text = article.title,
                                    style = FirefoxTheme.typography.body2,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (article.publishedLabel.isNotBlank()) {
                                    Text(
                                        text = article.publishedLabel,
                                        style = FirefoxTheme.typography.caption,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            if (index < articles.lastIndex) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickNoteWidgetCard(
    widget: HomeWidget.QuickNote,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onEdit: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit,
) {
    val accent = parseAccentColor(widget.accentHex) ?: MaterialTheme.colorScheme.primary
    val title = widget.title.ifBlank { stringResource(R.string.home_dashboard_widget_note) }

    WidgetCardShell(
        title = title,
        subtitle = null,
        accentColor = accent,
        canMoveUp = canMoveUp,
        canMoveDown = canMoveDown,
        extraMenuActions = listOf(stringResource(R.string.home_dashboard_edit) to onEdit),
        onCardClick = onEdit,
        onRefresh = null,
        onMoveUp = onMoveUp,
        onMoveDown = onMoveDown,
        onRemove = onRemove,
    ) {
        Text(
            text = widget.body.ifBlank { stringResource(R.string.home_dashboard_note_empty) },
            style = FirefoxTheme.typography.body2,
            color = if (widget.body.isNotBlank()) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 8,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun CountdownWidgetCard(
    widget: HomeWidget.Countdown,
    isResumed: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onEdit: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit,
) {
    val accent = parseAccentColor(widget.accentHex) ?: MaterialTheme.colorScheme.tertiary
    var todayKey by remember { mutableIntStateOf(0) }
    LaunchedEffect(isResumed) {
        if (isResumed) {
            todayKey++
            while (true) {
                val now = Calendar.getInstance()
                val nextMidnight = Calendar.getInstance().apply {
                    add(Calendar.DAY_OF_YEAR, 1)
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                val delayMs = (nextMidnight.timeInMillis - now.timeInMillis + 1000L).coerceAtLeast(1000L)
                delay(delayMs)
                todayKey++
            }
        }
    }
    val dayDiff = remember(widget.targetDate, todayKey) { computeDayDiff(widget.targetDate) }
    val displayText = when {
        dayDiff == null -> widget.targetDate
        dayDiff == 0 -> stringResource(R.string.home_dashboard_countdown_today)
        dayDiff == 1 -> stringResource(R.string.home_dashboard_countdown_one_day_left)
        dayDiff > 1 -> stringResource(R.string.home_dashboard_countdown_days_left, dayDiff)
        dayDiff == -1 -> stringResource(R.string.home_dashboard_countdown_one_day_ago)
        else -> stringResource(R.string.home_dashboard_countdown_days_ago, -dayDiff)
    }

    WidgetCardShell(
        title = widget.title,
        subtitle = widget.targetDate,
        accentColor = accent,
        canMoveUp = canMoveUp,
        canMoveDown = canMoveDown,
        extraMenuActions = listOf(stringResource(R.string.home_dashboard_edit) to onEdit),
        onCardClick = onEdit,
        onRefresh = null,
        onMoveUp = onMoveUp,
        onMoveDown = onMoveDown,
        onRemove = onRemove,
    ) {
        Text(
            text = displayText,
            style = FirefoxTheme.typography.headline6,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun ChecklistWidgetCard(
    widget: HomeWidget.Checklist,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onToggleItem: (itemId: String, checked: Boolean) -> Unit,
    onClearCompleted: () -> Unit,
    onEdit: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit,
) {
    val accent = parseAccentColor(widget.accentHex) ?: MaterialTheme.colorScheme.primary
    val title = widget.title.ifBlank { stringResource(R.string.home_dashboard_widget_checklist) }
    val completedCount = remember(widget.items) { widget.items.count { it.checked } }
    val subtitle = if (widget.items.isNotEmpty()) {
        stringResource(R.string.home_dashboard_checklist_progress, completedCount, widget.items.size)
    } else {
        null
    }
    val editLabel = stringResource(R.string.home_dashboard_edit)
    val clearLabel = stringResource(R.string.home_dashboard_checklist_clear_completed)
    val menuActions = buildList {
        add(editLabel to onEdit)
        if (completedCount > 0) {
            add(clearLabel to onClearCompleted)
        }
    }

    WidgetCardShell(
        title = title,
        subtitle = subtitle,
        accentColor = accent,
        canMoveUp = canMoveUp,
        canMoveDown = canMoveDown,
        extraMenuActions = menuActions,
        onCardClick = null,
        onRefresh = null,
        onMoveUp = onMoveUp,
        onMoveDown = onMoveDown,
        onRemove = onRemove,
    ) {
        if (widget.items.isEmpty()) {
            Text(
                text = stringResource(R.string.home_dashboard_checklist_empty),
                style = FirefoxTheme.typography.body2,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onEdit)
                    .padding(vertical = 4.dp),
            )
        } else {
            Column(modifier = Modifier.fillMaxWidth()) {
                widget.items.forEachIndexed { index, item ->
                    key(item.id) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onToggleItem(item.id, !item.checked) }
                                .padding(end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = item.checked,
                                onCheckedChange = { checked -> onToggleItem(item.id, checked) },
                            )
                            Text(
                                text = item.text,
                                style = FirefoxTheme.typography.body2.copy(
                                    textDecoration = if (item.checked) {
                                        TextDecoration.LineThrough
                                    } else {
                                        TextDecoration.None
                                    },
                                ),
                                color = if (item.checked) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (index < widget.items.lastIndex) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WorldClockWidgetCard(
    widget: HomeWidget.WorldClock,
    isResumed: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onToggle24Hour: () -> Unit,
    onEdit: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit,
) {
    val accent = parseAccentColor(widget.accentHex) ?: MaterialTheme.colorScheme.secondary
    val title = widget.title.ifBlank { stringResource(R.string.home_dashboard_widget_world_clock) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(isResumed) {
        if (isResumed) {
            while (true) {
                val current = System.currentTimeMillis()
                nowMs = current
                val delayMs = (MINUTE_MS - (current % MINUTE_MS)).coerceAtLeast(1000L)
                delay(delayMs)
            }
        }
    }

    val toggleLabel = if (widget.use24Hour) {
        stringResource(R.string.home_dashboard_world_clock_switch_12h)
    } else {
        stringResource(R.string.home_dashboard_world_clock_switch_24h)
    }
    val editLabel = stringResource(R.string.home_dashboard_edit)
    val todayLabel = stringResource(R.string.home_dashboard_world_clock_today)
    val tomorrowLabel = stringResource(R.string.home_dashboard_world_clock_tomorrow)
    val yesterdayLabel = stringResource(R.string.home_dashboard_world_clock_yesterday)

    WidgetCardShell(
        title = title,
        subtitle = null,
        accentColor = accent,
        canMoveUp = canMoveUp,
        canMoveDown = canMoveDown,
        extraMenuActions = listOf(
            toggleLabel to onToggle24Hour,
            editLabel to onEdit,
        ),
        onCardClick = onEdit,
        onRefresh = null,
        onMoveUp = onMoveUp,
        onMoveDown = onMoveDown,
        onRemove = onRemove,
    ) {
        if (widget.zones.isEmpty()) {
            Text(
                text = stringResource(R.string.home_dashboard_world_clock_empty),
                style = FirefoxTheme.typography.body2,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            val nowDate = Date(nowMs)
            val pattern = if (widget.use24Hour) "HH:mm" else "h:mm a"
            Column(modifier = Modifier.fillMaxWidth()) {
                widget.zones.forEachIndexed { index, zone ->
                    key(zone.zoneId) {
                        val tz = remember(zone.zoneId) { TimeZone.getTimeZone(zone.zoneId) }
                        val formattedTime = remember(zone.zoneId, pattern, nowMs / MINUTE_MS) {
                            SimpleDateFormat(pattern, Locale.getDefault()).apply {
                                timeZone = tz
                            }.format(nowDate)
                        }
                        val dayLabel = remember(zone.zoneId, nowMs / MINUTE_MS) {
                            when (computeZoneDayDelta(nowMs, tz)) {
                                1 -> tomorrowLabel
                                -1 -> yesterdayLabel
                                else -> todayLabel
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = zone.label,
                                    style = FirefoxTheme.typography.body2,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = dayLabel,
                                    style = FirefoxTheme.typography.caption,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = formattedTime,
                                style = FirefoxTheme.typography.headline6,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        if (index < widget.zones.lastIndex) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BookmarkFolderWidgetCard(
    widget: HomeWidget.BookmarkFolder,
    bookmarksStorage: BookmarksStorage,
    isResumed: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onOpenUrl: (String) -> Unit,
    onEdit: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit,
) {
    val accent = parseAccentColor(widget.accentHex) ?: MaterialTheme.colorScheme.tertiary
    var refreshTick by remember { mutableIntStateOf(0) }
    var loaded by remember(widget.folderGuid) { mutableStateOf(false) }
    var folderMissing by remember(widget.folderGuid) { mutableStateOf(false) }
    var items by remember(widget.folderGuid) { mutableStateOf<List<BookmarkCandidate>>(emptyList()) }
    var totalCount by remember(widget.folderGuid) { mutableIntStateOf(0) }

    LaunchedEffect(widget.folderGuid, refreshTick, isResumed) {
        if (isResumed || !loaded) {
            val outcome = withContext(Dispatchers.IO) {
                val node = bookmarksStorage.getTree(widget.folderGuid, recursive = false).getOrNull()
                if (node == null) {
                    null
                } else {
                    node.children.orEmpty()
                        .filter { child ->
                            child.type == BookmarkNodeType.ITEM &&
                                !child.url.isNullOrBlank() &&
                                HomeDashboardStorage.normalizeHttpUrl(child.url.orEmpty()) != null
                        }
                        .map { child ->
                            val url = child.url.orEmpty()
                            BookmarkCandidate(
                                title = child.title?.takeIf { it.isNotBlank() }
                                    ?: HomeDashboardStorage.deriveTitleFromUrl(url),
                                url = url,
                            )
                        }
                }
            }
            if (outcome == null) {
                folderMissing = true
                items = emptyList()
                totalCount = 0
            } else {
                folderMissing = false
                totalCount = outcome.size
                items = outcome.take(MAX_BOOKMARK_FOLDER_ITEMS)
            }
            loaded = true
        }
    }

    val subtitle = if (loaded && !folderMissing && totalCount > 0) {
        stringResource(R.string.home_dashboard_bookmark_folder_count, totalCount)
    } else {
        null
    }

    WidgetCardShell(
        title = widget.title.ifBlank { stringResource(R.string.home_dashboard_widget_bookmark_folder) },
        subtitle = subtitle,
        accentColor = accent,
        canMoveUp = canMoveUp,
        canMoveDown = canMoveDown,
        extraMenuActions = listOf(stringResource(R.string.home_dashboard_edit) to onEdit),
        onCardClick = null,
        onRefresh = { refreshTick++ },
        onMoveUp = onMoveUp,
        onMoveDown = onMoveDown,
        onRemove = onRemove,
    ) {
        when {
            !loaded -> WidgetLoadingRow()
            folderMissing -> Text(
                text = stringResource(R.string.home_dashboard_bookmark_folder_missing),
                style = FirefoxTheme.typography.body2,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            items.isEmpty() -> Text(
                text = stringResource(R.string.home_dashboard_bookmark_folder_empty),
                style = FirefoxTheme.typography.body2,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            else -> Column(modifier = Modifier.fillMaxWidth()) {
                items.forEachIndexed { index, item ->
                    key(index, item.url) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onOpenUrl(item.url) }
                                .padding(vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Favicon(
                                url = item.url,
                                size = 20.dp,
                                shape = RoundedCornerShape(6.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = item.title,
                                style = FirefoxTheme.typography.body2,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (index < items.lastIndex) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun computeZoneDayDelta(nowMs: Long, targetZone: TimeZone): Int {
    val utc = TimeZone.getTimeZone("UTC")
    val localCal = Calendar.getInstance().apply { timeInMillis = nowMs }
    val targetCal = Calendar.getInstance(targetZone).apply { timeInMillis = nowMs }

    val localMidnightUtc = Calendar.getInstance(utc).apply {
        clear()
        set(localCal.get(Calendar.YEAR), localCal.get(Calendar.MONTH), localCal.get(Calendar.DAY_OF_MONTH))
    }.timeInMillis
    val targetMidnightUtc = Calendar.getInstance(utc).apply {
        clear()
        set(targetCal.get(Calendar.YEAR), targetCal.get(Calendar.MONTH), targetCal.get(Calendar.DAY_OF_MONTH))
    }.timeInMillis
    val dayMs = 24L * 60L * 60L * 1000L
    return ((targetMidnightUtc - localMidnightUtc) / dayMs).toInt().coerceIn(-1, 1)
}

private fun computeDayDiff(isoDate: String): Int? {
    return try {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
        val target = fmt.parse(isoDate) ?: return null
        val targetCal = Calendar.getInstance().apply {
            time = target
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val todayCal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val diffMs = targetCal.timeInMillis - todayCal.timeInMillis
        val dayMs = 24L * 60L * 60L * 1000L
        Math.round(diffMs.toDouble() / dayMs.toDouble()).toInt()
    } catch (_: ParseException) {
        null
    }
}

@Composable
private fun WidgetLoadingRow() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(16.dp),
            strokeWidth = 2.dp,
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = stringResource(R.string.home_dashboard_loading),
            style = FirefoxTheme.typography.caption,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun WidgetErrorRow(
    message: String,
    onRetry: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onRetry)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = message,
            style = FirefoxTheme.typography.caption,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = stringResource(R.string.home_dashboard_retry),
            style = FirefoxTheme.typography.caption,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}
