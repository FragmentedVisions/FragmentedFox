/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.translations.preferences.downloadlanguages

import android.app.Dialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.fragment.app.DialogFragment
import androidx.navigation.fragment.findNavController
import androidx.navigation.fragment.navArgs
import mozilla.components.browser.state.action.TranslationsAction
import mozilla.components.browser.state.store.BrowserStore
import mozilla.components.concept.engine.translate.ModelManagementOptions
import mozilla.components.concept.engine.translate.ModelOperation
import mozilla.components.concept.engine.translate.ModelState
import mozilla.components.concept.engine.translate.OperationLevel
import org.mozilla.fenix.ext.requireComponents
import org.mozilla.fenix.ext.runIfFragmentIsAttached
import org.mozilla.fenix.theme.FirefoxTheme

/**
 * A fragment dialog displays a delete or download language.
 */
class LanguageDialogPreferenceFragment : DialogFragment() {
    private val args by navArgs<LanguageDialogPreferenceFragmentArgs>()
    private val browserStore: BrowserStore by lazy { requireComponents.core.store }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog =
        super.onCreateDialog(savedInstanceState).apply {
            setOnShowListener {
                setCanceledOnTouchOutside(false)
            }
        }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val view = ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        }
        when (args.modelState) {
            ModelState.NOT_DOWNLOADED,
            ModelState.ERROR_DOWNLOAD,
            -> setDownloadLanguageFileDialog(view)
            ModelState.DOWNLOADED,
            ModelState.ERROR_DELETION,
            -> setPrefDeleteLanguageFileDialog(view)
            ModelState.DOWNLOAD_IN_PROGRESS,
            ModelState.DELETION_IN_PROGRESS,
            -> {
                view.post {
                    runIfFragmentIsAttached {
                        findNavController().popBackStack()
                    }
                }
            }
        }
        return view
    }

    private fun setPrefDeleteLanguageFileDialog(composeView: ComposeView) {
        composeView.apply {
            setContent {
                FirefoxTheme {
                    DeleteLanguageFileDialog(
                        language = args.languageDisplayName,
                        isAllLanguagesItemType =
                        args.itemType ==
                            DownloadLanguageItemTypePreference.AllLanguages,
                        fileSizeFormatter = requireComponents.core.fileSizeFormatter,
                        fileSize = args.modelSize,
                        onConfirmDelete = {
                            if (args.itemType == DownloadLanguageItemTypePreference.AllLanguages) {
                                val options = ModelManagementOptions(
                                    operation = ModelOperation.DELETE,
                                    operationLevel = OperationLevel.ALL,
                                )
                                browserStore.dispatch(
                                    TranslationsAction.ManageLanguageModelsAction(
                                        options = options,
                                    ),
                                )
                            } else {
                                deleteOrDownloadModel(
                                    modelOperation = ModelOperation.DELETE,
                                    languageToManage = args.languageCode,
                                )
                            }
                            runIfFragmentIsAttached {
                                findNavController().popBackStack()
                            }
                        },
                        onCancel = { runIfFragmentIsAttached { findNavController().popBackStack() } },
                    )
                }
            }
        }
    }

    private fun setDownloadLanguageFileDialog(composeView: ComposeView) {
        composeView.apply {
            setContent {
                FirefoxTheme {
                    var checkBoxEnabled by rememberSaveable { mutableStateOf(false) }

                    DownloadLanguageFileDialog(
                        downloadLanguageDialogType = if (args.itemType ==
                            DownloadLanguageItemTypePreference.AllLanguages
                        ) {
                            DownloadLanguageFileDialogType.AllLanguages
                        } else {
                            DownloadLanguageFileDialogType.Default
                        },
                        fileSizeFormatter = requireComponents.core.fileSizeFormatter,
                        fileSize = args.modelSize,
                        isCheckBoxEnabled = checkBoxEnabled,
                        onSavingModeStateChange = { checkBoxEnabled = it },
                        onConfirmDownload = {
                            requireComponents.settings.ignoreTranslationsDataSaverWarning =
                                checkBoxEnabled

                            if (args.itemType == DownloadLanguageItemTypePreference.AllLanguages) {
                                val options = ModelManagementOptions(
                                    operation = ModelOperation.DOWNLOAD,
                                    operationLevel = OperationLevel.ALL,
                                )
                                browserStore.dispatch(
                                    TranslationsAction.ManageLanguageModelsAction(
                                        options = options,
                                    ),
                                )
                            } else {
                                deleteOrDownloadModel(
                                    modelOperation = ModelOperation.DOWNLOAD,
                                    languageToManage = args.languageCode,
                                )
                            }

                            runIfFragmentIsAttached {
                                findNavController().popBackStack()
                            }
                        },
                        onCancel = { runIfFragmentIsAttached { findNavController().popBackStack() } },
                    )
                }
            }
        }
    }

    private fun deleteOrDownloadModel(modelOperation: ModelOperation, languageToManage: String?) {
        val options = ModelManagementOptions(
            languageToManage = languageToManage,
            operation = modelOperation,
            operationLevel = OperationLevel.LANGUAGE,
        )
        browserStore.dispatch(
            TranslationsAction.ManageLanguageModelsAction(
                options = options,
            ),
        )
    }
}
