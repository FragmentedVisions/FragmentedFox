/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.library.history

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.paging.LoadState
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.SimpleItemAnimator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import mozilla.components.service.fxa.SyncEngine
import mozilla.components.service.fxa.manager.FxaAccountManager
import mozilla.components.service.fxa.sync.SyncReason
import org.mozilla.fenix.R
import org.mozilla.fenix.components.appstate.AppState
import org.mozilla.fenix.databinding.ComponentHistoryBinding
import org.mozilla.fenix.ext.components
import org.mozilla.fenix.library.LibraryPageView
import org.mozilla.fenix.theme.ThemeManager
import com.google.android.material.R as materialR

/**
 * View that contains and configures the History List
 */
@Suppress("LongParameterList")
class HistoryView(
    container: ViewGroup,
    val store: HistoryFragmentStore,
    val onZeroItemsLoaded: () -> Unit,
    val onRecentlyClosedClicked: () -> Unit,
    val onHistoryItemClicked: (History) -> Unit,
    val onDeleteInitiated: (Set<History>) -> Unit,
    val onEmptyStateChanged: (Boolean) -> Unit,
    private val accountManager: FxaAccountManager,
    private val scope: CoroutineScope,
) : LibraryPageView(container) {

    val binding = ComponentHistoryBinding.inflate(
        LayoutInflater.from(container.context),
        container,
        true,
    )

    var mode: HistoryFragmentState.Mode = HistoryFragmentState.Mode.Normal
        private set

    val historyAdapter = HistoryAdapter(
        store = store,
        onHistoryItemClicked = onHistoryItemClicked,
        onRecentlyClosedClicked = onRecentlyClosedClicked,
        onDeleteInitiated = onDeleteInitiated,
    ) { isEmpty ->
        onEmptyStateChanged(isEmpty)
    }.apply {
        addLoadStateListener {
            if (it.source.refresh is LoadState.NotLoading &&
                it.append.endOfPaginationReached &&
                itemCount < 1
            ) {
                onZeroItemsLoaded.invoke()
            }
        }
    }
    private val layoutManager = LinearLayoutManager(container.context)

    init {
        binding.historyList.apply {
            layoutManager = this@HistoryView.layoutManager
            adapter = historyAdapter
            (itemAnimator as SimpleItemAnimator).supportsChangeAnimations = false
        }

        val primaryTextColor = ThemeManager.resolveAttribute(materialR.attr.colorOnSurface, context)
        val primaryBackgroundColor =
            ThemeManager.resolveAttribute(materialR.attr.colorSurfaceContainerLowest, context)
        binding.swipeRefresh.apply {
            setColorSchemeResources(primaryTextColor)
            setProgressBackgroundColorSchemeResource(primaryBackgroundColor)
        }

        binding.swipeRefresh.setOnRefreshListener {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                binding.swipeRefresh.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
            }
            store.dispatch(HistoryFragmentAction.StartSync)
            scope.launch {
                try {
                    accountManager.syncNow(
                        reason = SyncReason.User,
                        debounce = true,
                        customEngineSubset = listOf(SyncEngine.History),
                    )
                } finally {
                    historyAdapter.refresh()
                    store.dispatch(HistoryFragmentAction.FinishSync)
                }
            }
        }
    }

    fun update(state: HistoryFragmentState) {
        binding.progressBar.isVisible = state.isDeletingItems
        binding.swipeRefresh.isRefreshing = state.mode === HistoryFragmentState.Mode.Syncing
        binding.swipeRefresh.isEnabled =
            state.mode === HistoryFragmentState.Mode.Normal || state.mode === HistoryFragmentState.Mode.Syncing
        mode = state.mode

        historyAdapter.updatePendingDeletionItems(state.pendingDeletionItems)

        updateEmptyState(userHasHistory = !state.isEmpty)

        historyAdapter.updateMode(state.mode)
        // We want to update the one item above the upper border of the screen, because
        // RecyclerView won't redraw it on scroll and onBindViewHolder() method won't be called.
        val firstVisible = layoutManager.findFirstVisibleItemPosition()
        val lastVisible = layoutManager.findLastVisibleItemPosition()
        if (firstVisible != androidx.recyclerview.widget.RecyclerView.NO_POSITION &&
            lastVisible != androidx.recyclerview.widget.RecyclerView.NO_POSITION
        ) {
            val first = (firstVisible - 1).coerceAtLeast(0)
            val count = (lastVisible + 1 - first).coerceAtLeast(0)
            historyAdapter.notifyItemRangeChanged(first, count)
        }

        when (val mode = state.mode) {
            is HistoryFragmentState.Mode.Normal -> {
                setUiForNormalMode(
                    context.getString(R.string.library_history),
                )
            }
            is HistoryFragmentState.Mode.Editing -> {
                setUiForSelectingMode(
                    context.getString(R.string.history_multi_select_title, mode.selectedItems.size),
                )
            }
            else -> {
                // no-op
            }
        }
    }

    /**
     * Updates the View with the latest changes to [AppState].
     */
    fun update(state: AppState) {
        historyAdapter.updatePendingDeletionItems(state.pendingDeletionHistoryItems)
        historyAdapter.notifyDataSetChanged()
    }

    private fun updateEmptyState(userHasHistory: Boolean) {
        binding.historyList.isInvisible = !userHasHistory
        binding.historyEmptyView.isVisible = !userHasHistory
        binding.topSpacer.isVisible = !userHasHistory

        with(binding.recentlyClosedNavEmpty) {
            recentlyClosedNav.setOnClickListener {
                onRecentlyClosedClicked()
            }
            val numRecentTabs = recentlyClosedNav.context.components.core.store.state.closedTabs.size
            recentlyClosedTabsDescription.text = String.format(
                context.getString(
                    if (numRecentTabs == 1) {
                        R.string.recently_closed_tab
                    } else {
                        R.string.recently_closed_tabs
                    },
                ),
                numRecentTabs,
            )
            recentlyClosedNav.isVisible = !userHasHistory
        }
    }
}
