/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.startupCrash

import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import mozilla.components.compose.base.annotation.FlexibleWindowLightDarkPreview
import mozilla.components.compose.base.button.FilledButton
import org.mozilla.fenix.R
import org.mozilla.fenix.theme.FirefoxTheme
import mozilla.components.ui.icons.R as iconsR

@Composable
internal fun StartupCrashScreen(onReopenClick: () -> Unit) {
    val scrollState = rememberScrollState()

    Surface {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ScreenImg()

            Spacer(modifier = Modifier.height(16.dp))

            ScreenText()

            Spacer(modifier = Modifier.height(24.dp))

            ReopenButton(onReopenClick)
        }
    }
}

@Composable
private fun ReopenButton(onReopenClick: () -> Unit) {
    FilledButton(
        text = stringResource(
            R.string.startup_crash_restart,
            stringResource(R.string.firefox),
        ),
        modifier = Modifier.fillMaxWidth(),
        icon = painterResource(iconsR.drawable.mozac_ic_checkmark_24),
        onClick = onReopenClick,
    )
}

@Composable
private fun ScreenImg() {
    Image(
        painter = if (!isSystemInDarkTheme()) {
            painterResource(id = R.drawable.fox_alert_crash_light)
        } else {
            painterResource(id = R.drawable.fox_alert_crash_dark)
        },
        contentDescription = null,
    )
}

@Composable
private fun ScreenText() {
    Column(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = stringResource(
                R.string.startup_crash_title,
                stringResource(R.string.firefox),
            ),
            style = FirefoxTheme.typography.headline5,
        )

        Text(
            text = stringResource(
                R.string.startup_crash_body,
                stringResource(R.string.firefox),
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = FirefoxTheme.typography.body2,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
@FlexibleWindowLightDarkPreview
internal fun StartupCrashScreenPreview() {
    FirefoxTheme {
        StartupCrashScreen(onReopenClick = {})
    }
}
