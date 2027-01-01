/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.settings.logins.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.os.PersistableBundle
import androidx.navigation.NavController
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mozilla.appservices.logins.LoginsApiException
import mozilla.components.concept.storage.LoginEntry
import mozilla.components.concept.storage.LoginsStorage
import mozilla.components.lib.state.Middleware
import mozilla.components.lib.state.Store
import org.mozilla.fenix.settings.SupportUtils

/**
 * A middleware for handling side-effects in response to [LoginsAction]s.
 *
 * @param loginsStorage Storage layer for reading and writing logins.
 * @param getNavController Fetch the NavController for navigating within the local Composable nav graph.
 * @param exitLogins Invoked when back is clicked while the navController's backstack is empty.
 * @param persistLoginsSortOrder Invoked to persist the new sorting order for logins.
 * @param navigateToImportDialog Invoked to navigate to the import passwords dialog.
 * @param openTab Invoked when opening a tab when a login url is clicked.
 * @param ioDispatcher Coroutine dispatcher for IO operations.
 * @param clipboardManager For copying logins URLs.
 */
@Suppress("LongParameterList")
internal class LoginsMiddleware(
    private val loginsStorage: LoginsStorage,
    private val getNavController: () -> NavController,
    private val exitLogins: () -> Unit,
    private val persistLoginsSortOrder: suspend (LoginsSortOrder) -> Unit,
    private val navigateToImportDialog: () -> Unit,
    private val openTab: (url: String, openInNewTab: Boolean) -> Unit,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clipboardManager: ClipboardManager?,
) : Middleware<LoginsState, LoginsAction> {

    private val ioScope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private var loadJob: Job? = null

    fun cancel() {
        ioScope.cancel()
    }

    @Suppress("LongMethod", "CyclomaticComplexMethod")
    override fun invoke(
        store: Store<LoginsState, LoginsAction>,
        next: (LoginsAction) -> Unit,
        action: LoginsAction,
    ) {
        val preReductionState = store.state
        next(action)

        when (action) {
            is LoginsListAppeared -> {
                store.loadLoginsList()
            }
            is SearchLogins -> {
                store.loadLoginsList()
            }
            is LoginsListBackClicked -> {
                exitLogins()
            }
            is LoginClicked -> {
                getNavController().navigate(LoginsDestinations.LOGIN_DETAILS)
            }
            is DetailLoginMenuAction.EditLoginMenuItemClicked -> {
                getNavController().navigate(LoginsDestinations.EDIT_LOGIN)
            }
            is LoginDeletionDialogAction.DeleteTapped -> {
                ioScope.launch {
                    val guid = preReductionState.loginsLoginDetailState?.login?.guid ?: return@launch
                    val deleted = try {
                        loginsStorage.delete(guid)
                        true
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        false
                    }
                    if (deleted) {
                        withContext(Dispatchers.Main) {
                            getNavController().popBackStack()
                        }
                    }
                }
            }
            is LoginsListSortMenuAction -> ioScope.launch {
                try {
                    persistLoginsSortOrder(store.state.sortOrder)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Best-effort preference persistence.
                }
            }
            is LearnMoreAboutSync -> {
                openTab(
                    SupportUtils.getGenericSumoURLForTopic(SupportUtils.SumoTopic.SYNC_SETUP),
                    true,
                )
            }
            is DetailLoginAction.GoToSiteClicked -> {
                openTab(action.url, true)
            }
            is LoginsDetailBackClicked -> {
                handleBackToList()
            }
            is DetailLoginAction.CopyUsernameClicked -> {
                handleUsernameClicked(action.username)
            }
            is DetailLoginAction.CopyPasswordClicked -> {
                handlePasswordClicked(action.password)
            }
            is AddLoginAction.InitAdd -> {
                getNavController().navigate(LoginsDestinations.ADD_LOGIN)
            }
            is AddLoginBackClicked -> {
                handleBackToList()
            }
            is AddLoginAction.AddLoginSaveClicked -> {
                store.handleAddLogin()
            }
            is EditLoginBackClicked -> {
                getNavController().popBackStack()
            }
            is EditLoginAction.SaveEditClicked -> {
                store.handleEditLogin(loginItem = action.login)
            }
            is ImportFileClicked -> {
                navigateToImportDialog()
            }
            is LoginsLoaded,
            is EditLoginAction.UsernameChanged,
            is EditLoginAction.PasswordChanged,
            is EditLoginAction.PasswordVisibilityChanged,
            is AddLoginAction.HostChanged,
            is AddLoginAction.UsernameChanged,
            is AddLoginAction.PasswordChanged,
            is DetailLoginAction.PasswordVisibilityChanged,
            is DetailLoginMenuAction.DeleteLoginMenuItemClicked,
            is LoginDeletionDialogAction.CancelTapped,
            is ImportPasswordsOverflowMenuClicked,
            is ImportPasswordsOverflowMenuDismissed,
                -> Unit
        }
    }

    private fun Store<LoginsState, LoginsAction>.loadLoginsList() {
        loadJob?.cancel()
        loadJob = ioScope.launch {
            val loginItems = try {
                loginsStorage.list().map { login ->
                    LoginItem(
                        guid = login.guid,
                        url = login.origin,
                        username = login.username,
                        password = login.password,
                        timeLastUsed = login.timeLastUsed,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList()
            }

            dispatch(LoginsLoaded(loginItems))
        }
    }

    private fun handleUsernameClicked(username: String) {
        val usernameClipData = ClipData.newPlainText("username", username)

        usernameClipData.apply {
            description.extras = PersistableBundle().apply {
                putBoolean("android.content.extra.IS_SENSITIVE", false)
            }
        }
        clipboardManager?.setPrimaryClip(usernameClipData)
    }

    private fun handlePasswordClicked(password: String) {
        val passwordClipData = ClipData.newPlainText("password", password)

        passwordClipData.apply {
            description.extras = PersistableBundle().apply {
                putBoolean("android.content.extra.IS_SENSITIVE", true)
            }
        }
        clipboardManager?.setPrimaryClip(passwordClipData)
    }

    private fun Store<LoginsState, LoginsAction>.handleAddLogin() =
        ioScope.launch {
            val host = state.loginsAddLoginState?.host ?: ""
            val newLoginToAdd = LoginEntry(
                origin = host,
                formActionOrigin = host,
                httpRealm = null,
                username = state.loginsAddLoginState?.username ?: "",
                password = state.loginsAddLoginState?.password ?: "",
            )

            try {
                val loginAdded = loginsStorage.add(newLoginToAdd)
                withContext(Dispatchers.Main) {
                    dispatch(
                        LoginClicked(
                            LoginItem(
                                guid = loginAdded.guid,
                                url = loginAdded.origin,
                                username = loginAdded.username,
                                password = loginAdded.password,
                            ),
                        ),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: LoginsApiException) {
                // Keep user on add screen if login storage rejects the entry.
            } catch (_: Exception) {
                // Keep user on add screen if storage fails.
            }
        }

    private fun handleBackToList() {
        val popped = getNavController().popBackStack(LoginsDestinations.LIST, inclusive = false)
        if (!popped) {
            exitLogins()
        }
    }

    private fun Store<LoginsState, LoginsAction>.handleEditLogin(loginItem: LoginItem) =
        ioScope.launch {
            val updatedLogin = LoginEntry(
                origin = loginItem.url,
                formActionOrigin = loginItem.url,
                httpRealm = null,
                username = state.loginsEditLoginState?.newUsername ?: loginItem.username,
                password = state.loginsEditLoginState?.newPassword ?: loginItem.password,
            )

            try {
                val loginEdited = loginsStorage.update(loginItem.guid, updatedLogin)
                withContext(Dispatchers.Main) {
                    dispatch(
                        LoginClicked(
                            LoginItem(
                                guid = loginEdited.guid,
                                url = loginEdited.origin,
                                username = loginEdited.username,
                                password = loginEdited.password,
                            ),
                        ),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: LoginsApiException) {
                // Keep user on edit screen if login storage rejects the update.
            } catch (_: Exception) {
                // Keep user on edit screen if storage fails.
            }
        }
}
