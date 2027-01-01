/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package mozilla.components.feature.password.importer

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import mozilla.components.concept.passwords.file.PasswordsFileImporter
import mozilla.components.lib.state.Middleware
import mozilla.components.lib.state.Store
import kotlin.time.Duration.Companion.seconds

/**
 * [Middleware] that handles side-effects for [PasswordsImporterAction]s.
 *
 * @param lifecycleScope [CoroutineScope] used to launch import work.
 */
class PasswordsImporterMiddleware(
    private val importer: PasswordsFileImporter,
    private val lifecycleScope: CoroutineScope,
) : Middleware<PasswordsImporterState, PasswordsImporterAction> {
    private var importJob: Job? = null

    override fun invoke(
        store: Store<PasswordsImporterState, PasswordsImporterAction>,
        next: (PasswordsImporterAction) -> Unit,
        action: PasswordsImporterAction,
    ) {
        if (action is PasswordsImporterAction.ImportCanceled) {
            if (importJob?.isActive == true) {
                importJob?.cancel()
                importJob = null
                next(action)
            }
            return
        }

        next(action)
        when (action) {
            is PasswordsImporterAction.FileSelected -> {
                importJob = lifecycleScope.launch {
                    store.dispatch(PasswordsImporterAction.ImportStarted)

                    // Wait before starting the import so the loading state does not flash
                    // and a cancel during the wait prevents any writes to storage.
                    delay(1.seconds)
                    importer.importPasswordsFromUri(action.uri)
                        .onFailure { store.dispatch(PasswordsImporterAction.ImportFailed) }
                        .onSuccess { store.dispatch(PasswordsImporterAction.ImportFinished(it.count)) }
                }
            }

            PasswordsImporterAction.ImportCanceled,
            PasswordsImporterAction.FileSelectionCanceled,
            PasswordsImporterAction.ImportStarted,
            PasswordsImporterAction.ViewAppeared,
            is PasswordsImporterAction.ImportFinished,
            PasswordsImporterAction.ImportFailed,
                -> Unit
        }
    }
}
