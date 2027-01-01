/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.settings.trustpanel.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import mozilla.components.compose.base.utils.parseHtml
import org.mozilla.fenix.R
import org.mozilla.fenix.theme.FirefoxTheme

/**
 * Clear Site Data Dialog.
 *
 * @param baseDomain The base domain of the current website.
 * @param onClearSiteDataClick Invoked when the user clicks on the "CLEAR" dialog button.
 * @param onCancelClick Invoked when the user clicks on the "CANCEL" dialog button.
 */
@Composable
fun ClearSiteDataDialog(
    baseDomain: String,
    onClearSiteDataClick: () -> Unit,
    onCancelClick: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onCancelClick,
        shape = RoundedCornerShape(16.dp),
        containerColor = MaterialTheme.colorScheme.surfaceBright,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        title = {
            Text(
                text = stringResource(id = R.string.clear_site_data),
                style = FirefoxTheme.typography.headline6,
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Text(
                text = parseHtml(stringResource(id = R.string.clear_site_data_dialog_description, baseDomain)),
                style = FirefoxTheme.typography.body2,
            )
        },
        confirmButton = {
            TextButton(
                onClick = onClearSiteDataClick,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.error,
                ),
            ) {
                Text(
                    text = stringResource(id = R.string.clear_site_data_dialog_positive_button_text),
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onCancelClick,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            ) {
                Text(text = stringResource(id = R.string.clear_site_data_dialog_negative_button_text))
            }
        },
    )
}

@Composable
@PreviewLightDark
private fun ClearSiteDataDialogPreview() {
    FirefoxTheme {
        ClearSiteDataDialog(
            baseDomain = "example.com",
            onClearSiteDataClick = {},
            onCancelClick = {},
        )
    }
}
