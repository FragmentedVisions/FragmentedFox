/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.settings.trustpanel.ui

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.unit.dp
import mozilla.components.support.ktx.kotlin.tryGetHostFromUrl
import org.mozilla.fenix.compose.Favicon
import org.mozilla.fenix.settings.trustpanel.store.WebsiteInfoState
import org.mozilla.fenix.theme.FirefoxTheme
import org.mozilla.fenix.theme.PreviewThemeProvider
import org.mozilla.fenix.theme.Theme

private val ICON_CONTAINER_SIZE = 36.dp
private val ICON_SIZE = 20.dp
private val ICON_CONTAINER_SHAPE = RoundedCornerShape(10.dp)
private val INNER_ICON_SHAPE = RoundedCornerShape(6.dp)

@Composable
internal fun ProtectionPanelHeader(
    websiteInfoState: WebsiteInfoState,
    icon: Bitmap?,
    modifier: Modifier = Modifier,
    isPrivate: Boolean = false,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ProtectionPanelIcon(url = websiteInfoState.websiteUrl, icon = icon, isPrivate = isPrivate)

        Spacer(modifier = Modifier.width(14.dp))

        Column(
            modifier = Modifier.weight(1f),
        ) {
            Text(
                text = websiteInfoState.websiteTitle.ifEmpty {
                    websiteInfoState.websiteUrl.tryGetHostFromUrl()
                },
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                style = FirefoxTheme.typography.headline7,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics {
                    testTagsAsResourceId = true
                    testTag = "unified.trust.panel.website"
                },
            )

            if (websiteInfoState.websiteTitle.isNotEmpty()) {
                Text(
                    text = websiteInfoState.websiteUrl.tryGetHostFromUrl(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = FirefoxTheme.typography.body2,
                    modifier = Modifier.semantics {
                        testTagsAsResourceId = true
                        testTag = "unified.trust.panel.website.url"
                    },
                )
            }
        }
    }
}

@Composable
private fun ProtectionPanelIcon(
    url: String,
    icon: Bitmap?,
    isPrivate: Boolean,
) {
    Box(
        modifier = Modifier
            .size(ICON_CONTAINER_SIZE)
            .background(
                color = MaterialTheme.colorScheme.surfaceBright,
                shape = ICON_CONTAINER_SHAPE,
            )
            .border(
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                shape = ICON_CONTAINER_SHAPE,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null && !icon.isRecycled) {
            Image(
                bitmap = icon.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier
                    .size(ICON_SIZE)
                    .clip(INNER_ICON_SHAPE),
            )
        } else {
            Favicon(
                url = url,
                size = ICON_SIZE,
                isPrivate = isPrivate,
                shape = INNER_ICON_SHAPE,
            )
        }
    }
}

@Preview
@Composable
private fun ProtectionPanelHeaderPreview(
    @PreviewParameter(PreviewThemeProvider::class) theme: Theme,
) {
    FirefoxTheme(theme) {
        ProtectionPanelHeader(
            websiteInfoState = WebsiteInfoState(
                isSecured = true,
                websiteUrl = "https://www.mozilla.org",
                websiteTitle = "Mozilla",
                certificate = null,
            ),
            icon = null,
            modifier = Modifier.background(color = MaterialTheme.colorScheme.surface),
        )
    }
}

@Preview
@Composable
private fun ProtectionPanelHeaderUrlAsTitlePreview(
    @PreviewParameter(PreviewThemeProvider::class) theme: Theme,
) {
    FirefoxTheme(theme) {
        ProtectionPanelHeader(
            websiteInfoState = WebsiteInfoState(
                isSecured = true,
                websiteUrl = "https://www.mozilla.org",
                websiteTitle = "",
                certificate = null,
            ),
            icon = null,
            modifier = Modifier.background(color = MaterialTheme.colorScheme.surface),
        )
    }
}
