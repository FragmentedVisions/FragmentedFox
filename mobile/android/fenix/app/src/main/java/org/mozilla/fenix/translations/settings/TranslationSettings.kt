/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.translations.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.unit.dp
import mozilla.components.compose.base.InfoCard
import mozilla.components.compose.base.InfoType
import mozilla.components.compose.base.LinkText
import mozilla.components.compose.base.LinkTextState
import mozilla.components.concept.engine.translate.TranslationError
import org.mozilla.fenix.R
import org.mozilla.fenix.compose.list.SwitchListItem
import org.mozilla.fenix.compose.list.TextListItem
import org.mozilla.fenix.settings.SupportUtils
import org.mozilla.fenix.theme.FirefoxTheme
import org.mozilla.fenix.theme.PreviewThemeProvider
import org.mozilla.fenix.theme.Theme
import org.mozilla.fenix.translations.TranslationSettingsScreenOption
import org.mozilla.fenix.translations.TranslationSwitchItem

/**
 * Translation Settings Fragment.
 *
 * @param state The state of the translations settings screen.
 * @param pageSettingsError Could not load page settings error.
 * @param onAutomaticTranslationClicked Invoked when the user clicks on the "Automatic Translation" button.
 * @param onNeverTranslationClicked Invoked when the user clicks on the "Never Translation" button.
 * @param onDownloadLanguageClicked Invoked when the user clicks on the "Download Language" button.
 * @param onFeatureControlToggled Invoked when the user toggles the translations feature on or off.
 * @param onNavigateToUrl Invoked when the user performs an action requiring navigating to a web page.
 */
@Suppress("LongMethod", "CognitiveComplexMethod")
@Composable
fun TranslationSettings(
    state: TranslationsSettingsState,
    pageSettingsError: TranslationError? = null,
    onAutomaticTranslationClicked: () -> Unit,
    onNeverTranslationClicked: () -> Unit,
    onDownloadLanguageClicked: () -> Unit,
    onFeatureControlToggled: (enabled: Boolean) -> Unit = {},
    onNavigateToUrl: (url: String) -> Unit = {},
) {
    val showHeader = state.showAutomaticTranslations || state.showNeverTranslate || state.showDownloads

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surface,
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceBright,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        TranslationsControlSwitchItem(
                            enabled = state.translationsEnabled,
                            onFeatureControlToggled = onFeatureControlToggled,
                            onNavigateToUrl = onNavigateToUrl,
                        )

                        state.switchItems.forEach { item: TranslationSwitchItem ->
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            SwitchListItem(
                                label = item.textLabel,
                                checked = item.isChecked,
                                enabled = state.translationsEnabled && item.isEnabled,
                                maxLabelLines = Int.MAX_VALUE,
                                showSwitchAfter = true,
                            ) { checked ->
                                item.onStateChange.invoke(
                                    item.type,
                                    checked,
                                )
                            }
                        }
                    }
                }
            }

            if (pageSettingsError != null) {
                item {
                    TranslationPageSettingsErrorWarning()
                }
            } else if (showHeader) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(id = R.string.translation_settings_translation_preference),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp)
                                .semantics { heading() },
                            color = MaterialTheme.colorScheme.onSurface.copy(
                                alpha = if (state.translationsEnabled) 1.0f else 0.3f,
                            ),
                            style = FirefoxTheme.typography.headline8,
                        )

                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceBright,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                val rows = buildList<@Composable () -> Unit> {
                                    if (state.showAutomaticTranslations) {
                                        add {
                                            TextListItem(
                                                label = stringResource(id = R.string.translation_settings_automatic_translation),
                                                enabled = state.translationsEnabled,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .defaultMinSize(minHeight = 56.dp)
                                                    .wrapContentHeight(),
                                                onClick = { onAutomaticTranslationClicked() },
                                            )
                                        }
                                    }
                                    if (state.showNeverTranslate) {
                                        add {
                                            TextListItem(
                                                label = stringResource(id = R.string.translation_settings_automatic_never_translate_sites),
                                                enabled = state.translationsEnabled,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .defaultMinSize(minHeight = 56.dp)
                                                    .wrapContentHeight(),
                                                onClick = { onNeverTranslationClicked() },
                                            )
                                        }
                                    }
                                    if (state.showDownloads) {
                                        add {
                                            TextListItem(
                                                label = stringResource(id = R.string.translation_settings_download_language),
                                                enabled = state.translationsEnabled,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .defaultMinSize(minHeight = 56.dp)
                                                    .wrapContentHeight(),
                                                onClick = { onDownloadLanguageClicked() },
                                            )
                                        }
                                    }
                                }
                                rows.forEachIndexed { index, row ->
                                    row()
                                    if (index < rows.lastIndex) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    }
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
private fun TranslationsControlSwitchItem(
    enabled: Boolean = false,
    onFeatureControlToggled: (enabled: Boolean) -> Unit,
    onNavigateToUrl: (url: String) -> Unit,
) {
    SwitchListItem(
        label = stringResource(R.string.translation_settings_control_title),
        description = stringResource(R.string.translation_settings_control_description),
        checked = enabled,
        maxLabelLines = Int.MAX_VALUE,
        maxDescriptionLines = Int.MAX_VALUE,
        showSwitchAfter = true,
        onClick = onFeatureControlToggled,
    )
    Box(
        modifier = Modifier
            .heightIn(min = 32.dp)
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        LinkText(
            text = stringResource(R.string.translation_settings_control_learn_more),
            linkTextStates = listOf(
                LinkTextState(
                    text = stringResource(R.string.translation_settings_control_learn_more),
                    url = resolveTranslationsSumoUrl(),
                    onClick = onNavigateToUrl,
                ),
            ),
            textAlign = TextAlign.Start,
            linkTextDecoration = TextDecoration.Underline,
        )
    }
}

/**
 * Resolves a [SupportUtils.SumoTopic] to a url
 */
@Composable
private fun resolveTranslationsSumoUrl(): String {
    return SupportUtils.getSumoURLForTopic(LocalContext.current, SupportUtils.SumoTopic.TRANSLATIONS)
}

@Composable
private fun TranslationPageSettingsErrorWarning() {
    val modifier = Modifier
        .fillMaxWidth()
        .defaultMinSize(minHeight = 56.dp)
        .wrapContentHeight()

    InfoCard(
        description = stringResource(id = R.string.translation_option_bottom_sheet_error_warning_text),
        type = InfoType.Warning,
        verticalRowAlignment = Alignment.CenterVertically,
        modifier = modifier,
    )
}

/**
 * Return a list of Translation option switch list item.
 */
@Composable
internal fun getTranslationSettingsSwitchList(): List<TranslationSwitchItem> {
    return mutableListOf<TranslationSwitchItem>().apply {
        add(
            TranslationSwitchItem(
                type = TranslationSettingsScreenOption.OfferToTranslate(hasDivider = false),
                textLabel = stringResource(R.string.translation_settings_offer_to_translate),
                isChecked = true,
                isEnabled = true,
                onStateChange = { _, _ -> },
            ),
        )
        add(
            TranslationSwitchItem(
                type = TranslationSettingsScreenOption.AlwaysDownloadInSavingMode(hasDivider = true),
                textLabel = stringResource(R.string.translation_settings_always_download),
                isChecked = false,
                isEnabled = true,
                onStateChange = { _, _ -> },
            ),
        )
    }
}

@Preview
@Composable
private fun TranslationSettingsPreview(
    @PreviewParameter(PreviewThemeProvider::class) theme: Theme,
) {
    FirefoxTheme(theme) {
        TranslationSettings(
            state = TranslationsSettingsState(
                showAutomaticTranslations = true,
                showNeverTranslate = true,
                showDownloads = true,
                translationsEnabled = true,
                switchItems = getTranslationSettingsSwitchList(),
            ),
            onAutomaticTranslationClicked = {},
            onDownloadLanguageClicked = {},
            onNeverTranslationClicked = {},
        )
    }
}
