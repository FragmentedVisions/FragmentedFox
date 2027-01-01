/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package mozilla.components.feature.protection.dashboard

import androidx.annotation.DrawableRes
import androidx.annotation.PluralsRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import mozilla.components.compose.base.theme.AcornTheme
import mozilla.components.feature.protection.dashboard.facts.emitTrackerCategoryTappedFact
import java.text.NumberFormat
import kotlin.math.roundToInt
import mozilla.components.ui.icons.R as iconsR

private val DASHBOARD_CARD_SHAPE = RoundedCornerShape(16.dp)
private val ICON_BADGE_SHAPE = RoundedCornerShape(10.dp)
private val HERO_BADGE_SHAPE = RoundedCornerShape(16.dp)

/**
 * Composable for the Tracker Protection Dashboard.
 *
 * @param modifier Modifier to be applied to the dashboard.
 * @param appName Application name used in the dashboard header to promote the trackers blocking feature.
 * @param totalTrackersBlocked Total number of trackers blocked this week.
 * @param sitesCount Number of sites the trackers were blocked on.
 * @param dataSavedMB Approximate data saved in megabytes, or null if not available.
 * @param trackersBlocked Breakdown of trackers blocked by their category.
 * @param totalTrackersBlockedAllTime Total number of trackers blocked since [trackingSinceDate].
 * The footer is hidden when this is 0 or [trackingSinceDate] is null.
 * @param trackingSinceDate Pre-formatted date from which the all-time blocking has been tracked.
 * @param contentPadding Inner padding for the weekly stats card content.
 * Allows pushing the content down while leaving room for an overlay
 * (e.g. a bottom sheet handle) above the title.
 * @param settingsTitle Optional title for a quick-action row linking to tracking protection settings.
 * @param settingsSummary Optional summary label showing the current tracking protection mode.
 * @param onSettingsClick Optional callback invoked when the settings quick-action card is tapped.
 */
@Composable
fun TrackerProtectionDashboard(
    modifier: Modifier = Modifier,
    appName: String,
    totalTrackersBlocked: Int,
    sitesCount: Int,
    dataSavedMB: Int? = null,
    trackersBlocked: List<TrackersBlockedCategory> = emptyList(),
    totalTrackersBlockedAllTime: Int = 0,
    trackingSinceDate: String? = null,
    contentPadding: PaddingValues = PaddingValues(),
    settingsTitle: String? = null,
    settingsSummary: String? = null,
    onSettingsClick: (() -> Unit)? = null,
) {
    val colors = rememberProtectionsDashboardColors()
    val totalCount = trackersBlocked.sumOf { it.count }

    Column(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surface)
            .verticalScroll(rememberScrollState()),
    ) {
        WeeklyStatsCard(
            appName = appName,
            totalTrackersBlocked = totalTrackersBlocked,
            sitesCount = sitesCount,
            dataSavedMB = dataSavedMB,
            colors = colors,
            contentPadding = contentPadding,
        )

        if (trackersBlocked.isNotEmpty()) {
            TrackerBreakdownSection(
                trackersBlocked = trackersBlocked,
                maxCount = trackersBlocked.maxOfOrNull { it.count } ?: 1,
                totalCount = totalCount,
                colors = colors,
            )
        }

        if (settingsTitle != null && onSettingsClick != null) {
            Spacer(modifier = Modifier.height(16.dp))
            ProtectionSettingsCard(
                title = settingsTitle,
                summary = settingsSummary,
                onClick = onSettingsClick,
            )
        }

        if (totalTrackersBlockedAllTime > 0 && trackingSinceDate != null) {
            TotalTrackersFooter(
                totalTrackersBlockedAllTime = totalTrackersBlockedAllTime,
                trackingSinceDate = trackingSinceDate,
            )
        } else {
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun WeeklyStatsCard(
    appName: String,
    totalTrackersBlocked: Int,
    sitesCount: Int,
    dataSavedMB: Int?,
    colors: ProtectionsDashboardColors,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
) {
    val glowBrush = Brush.verticalGradient(
        colors = listOf(
            colors.gradientStart.copy(alpha = 0.32f),
            Color.Transparent,
        ),
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .background(glowBrush),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding)
                .padding(horizontal = AcornTheme.layout.space.dynamic200)
                .padding(top = 12.dp, bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (totalTrackersBlocked == 0) {
                WeeklyStatsEmptyContent(
                    appName = appName,
                    accentColor = colors.progressBar,
                )
            } else {
                WeeklyStatsContent(
                    totalTrackersBlocked = totalTrackersBlocked,
                    sitesCount = sitesCount,
                    dataSavedMB = dataSavedMB,
                    colors = colors,
                )
            }
        }
    }
}

@Composable
private fun ShieldBadge(
    accentColor: Color,
    size: Dp = 52.dp,
    iconSize: Dp = 26.dp,
) {
    Box(
        modifier = Modifier
            .size(size)
            .background(
                color = accentColor.copy(alpha = 0.14f),
                shape = HERO_BADGE_SHAPE,
            )
            .border(
                border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
                shape = HERO_BADGE_SHAPE,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(iconsR.drawable.mozac_ic_shield_checkmark_24),
            contentDescription = null,
            modifier = Modifier.size(iconSize),
            tint = accentColor,
        )
    }
}

@Composable
private fun WeeklyStatsEmptyContent(
    appName: String,
    accentColor: Color,
) {
    ShieldBadge(
        accentColor = accentColor,
        size = 48.dp,
        iconSize = 24.dp,
    )

    Spacer(modifier = Modifier.height(12.dp))

    Text(
        text = stringResource(R.string.mozac_protections_dashboard_empty_title, appName),
        modifier = Modifier.semantics { heading() },
        style = AcornTheme.typography.subtitle1,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
    )

    Spacer(modifier = Modifier.height(4.dp))

    Text(
        text = stringResource(R.string.mozac_protections_dashboard_empty_subtitle),
        style = AcornTheme.typography.body2,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun WeeklyStatsContent(
    totalTrackersBlocked: Int,
    sitesCount: Int,
    dataSavedMB: Int?,
    colors: ProtectionsDashboardColors,
) {
    val formattedCount = NumberFormat.getIntegerInstance().format(totalTrackersBlocked)

    Column(
        modifier = Modifier.semantics(mergeDescendants = true) { heading() },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ShieldBadge(accentColor = colors.progressBar)

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = formattedCount,
            fontSize = 44.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            letterSpacing = 0.18.sp,
        )

        Text(
            text = stringResource(R.string.mozac_protections_dashboard_trackers_blocked_this_week_title),
            style = AcornTheme.typography.body2,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )

        if (sitesCount > 0) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = pluralStringResource(
                    // If we are to use these in the future, move out string from static_strings.xml
                    R.plurals.mozac_protections_dashboard_across_sites,
                    sitesCount,
                    sitesCount,
                ),
                style = AcornTheme.typography.body2,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }

    dataSavedMB?.takeIf { it > 0 }?.let { dataSaved ->
        Spacer(modifier = Modifier.height(AcornTheme.layout.space.dynamic100))

        DataSavedChip(
            dataSavedMB = dataSaved,
            colors = colors,
        )
    }
}

@Composable
private fun DataSavedChip(
    dataSavedMB: Int,
    colors: ProtectionsDashboardColors,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.semantics { heading() },
        shape = MaterialTheme.shapes.small,
        color = colors.chipBackground,
    ) {
        Text(
            text = pluralStringResource(
                // If we are to use these in the future, move out string from static_strings.xml
                R.plurals.mozac_protections_dashboard_data_saved,
                dataSavedMB,
                dataSavedMB,
            ),
            modifier = Modifier.padding(
                horizontal = AcornTheme.layout.space.static100,
                vertical = AcornTheme.layout.space.static25,
            ),
            style = AcornTheme.typography.subtitle1,
            color = colors.chipText,
        )
    }
}

@Composable
private fun TrackerBreakdownSection(
    trackersBlocked: List<TrackersBlockedCategory>,
    maxCount: Int,
    totalCount: Int,
    colors: ProtectionsDashboardColors,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.mozac_protections_dashboard_breakdown_title),
            modifier = Modifier
                .padding(horizontal = 20.dp)
                .padding(bottom = 8.dp)
                .semantics { heading() },
            style = AcornTheme.typography.subtitle2,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clip(DASHBOARD_CARD_SHAPE)
                .background(MaterialTheme.colorScheme.surfaceBright)
                .border(
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                    shape = DASHBOARD_CARD_SHAPE,
                ),
        ) {
            trackersBlocked.forEachIndexed { index, category ->
                TrackerCategoryRow(
                    trackersBlocked = category,
                    maxCount = maxCount,
                    totalCount = totalCount,
                    colors = colors,
                )
                if (index < trackersBlocked.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f),
                    )
                }
            }
        }
    }
}

@Composable
private fun ProtectionSettingsCard(
    title: String,
    summary: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(DASHBOARD_CARD_SHAPE)
            .background(MaterialTheme.colorScheme.surfaceBright)
            .border(
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                shape = DASHBOARD_CARD_SHAPE,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .background(
                    color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f),
                    shape = ICON_BADGE_SHAPE,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(iconsR.drawable.mozac_ic_settings_24),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = AcornTheme.typography.body1,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!summary.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = summary,
                    style = AcornTheme.typography.body2,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        Icon(
            painter = painterResource(iconsR.drawable.mozac_ic_chevron_right_16),
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun TotalTrackersFooter(
    totalTrackersBlockedAllTime: Int,
    trackingSinceDate: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = pluralStringResource(
            R.plurals.mozac_protections_dashboard_total_blocked_since_2,
            totalTrackersBlockedAllTime,
            totalTrackersBlockedAllTime,
            trackingSinceDate,
        ),
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 16.dp, bottom = 24.dp, start = 20.dp, end = 20.dp),
        style = AcornTheme.typography.caption,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun TrackerCategoryRow(
    trackersBlocked: TrackersBlockedCategory,
    maxCount: Int,
    totalCount: Int,
    colors: ProtectionsDashboardColors,
    modifier: Modifier = Modifier,
) {
    val isEmpty = trackersBlocked.count == 0
    val contentColor = if (isEmpty) {
        MaterialTheme.colorScheme.onSurfaceVariant
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val badgeBackground = if (isEmpty) {
        MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f)
    } else {
        colors.progressBar.copy(alpha = 0.12f)
    }
    val iconTint = if (isEmpty) {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
    } else {
        colors.progressBar
    }
    val trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .pointerInput(trackersBlocked.category) {
                detectTapGestures(onTap = { emitTrackerCategoryTappedFact(trackersBlocked.category) })
            }
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .background(
                    color = badgeBackground,
                    shape = ICON_BADGE_SHAPE,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(trackersBlocked.icon),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = iconTint,
            )
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = pluralStringResource(trackersBlocked.name, trackersBlocked.count, trackersBlocked.count),
                    modifier = Modifier.weight(1f),
                    style = AcornTheme.typography.body1,
                    fontWeight = if (isEmpty) FontWeight.Normal else FontWeight.Medium,
                    color = contentColor,
                    textAlign = TextAlign.Start,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                if (!isEmpty && totalCount > 0) {
                    val percent = ((trackersBlocked.count.toFloat() / totalCount) * 100f)
                        .roundToInt()
                        .coerceAtLeast(1)
                    Text(
                        text = "$percent%",
                        style = AcornTheme.typography.caption,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            val fraction = if (maxCount > 0) {
                (trackersBlocked.count.toFloat() / maxCount).coerceIn(0f, 1f)
            } else {
                0f
            }
            val trackHeight = 5.dp
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(trackHeight),
            ) {
                val strokeWidth = trackHeight.toPx()
                val y = size.height / 2
                val radius = CornerRadius(strokeWidth / 2)

                drawRoundRect(
                    color = trackColor,
                    size = Size(size.width, strokeWidth),
                    topLeft = Offset(0f, y - strokeWidth / 2),
                    cornerRadius = radius,
                )

                if (!isEmpty && fraction > 0f) {
                    val activeWidth = (size.width * fraction).coerceAtLeast(strokeWidth)
                    drawRoundRect(
                        color = colors.progressBar,
                        size = Size(activeWidth, strokeWidth),
                        topLeft = Offset(0f, y - strokeWidth / 2),
                        cornerRadius = radius,
                    )
                }
            }
        }
    }
}

@PreviewLightDark
@Composable
@Suppress("MagicNumber")
private fun EmptyTrackerProtectionDashboardPreview() {
    AcornTheme {
        Surface {
            Column(
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(vertical = AcornTheme.layout.space.static200),
            ) {
                WeeklyStatsCard(
                    appName = "FragmentedFox",
                    totalTrackersBlocked = 0,
                    sitesCount = 0,
                    dataSavedMB = 0,
                    colors = previewDashboardColors(),
                )
            }
        }
    }
}

@PreviewLightDark
@Composable
@Suppress("MagicNumber")
private fun TrackerProtectionDashboardPreview() {
    val trackersBlocked = listOf(
        TrackersBlockedCategory(
            icon = iconsR.drawable.mozac_ic_cookies_24,
            name = R.plurals.protections_dashboard_category_cookies,
            count = 8,
            category = TrackerCategory.CROSS_SITE_COOKIES,
        ),
        TrackersBlockedCategory(
            icon = iconsR.drawable.mozac_ic_social_tracker_24,
            name = R.plurals.protections_dashboard_category_social,
            count = 0,
            category = TrackerCategory.SOCIAL_MEDIA_TRACKERS,
        ),
        TrackersBlockedCategory(
            icon = iconsR.drawable.mozac_ic_fingerprinter_24,
            name = R.plurals.protections_dashboard_category_fingerprinters,
            count = 28,
            category = TrackerCategory.FINGERPRINTERS,
        ),
        TrackersBlockedCategory(
            icon = iconsR.drawable.mozac_ic_image_24,
            name = R.plurals.protections_dashboard_category_tracking_content,
            count = 80,
            category = TrackerCategory.TRACKING_CONTENT,
        ),
    )
    AcornTheme {
        Surface {
            Column(
                modifier = Modifier.background(MaterialTheme.colorScheme.surface),
            ) {
                WeeklyStatsCard(
                    appName = "FragmentedFox",
                    totalTrackersBlocked = 116,
                    sitesCount = 0,
                    dataSavedMB = 0,
                    colors = previewDashboardColors(),
                )
                TrackerBreakdownSection(
                    trackersBlocked = trackersBlocked,
                    maxCount = trackersBlocked.maxOfOrNull { it.count } ?: 1,
                    totalCount = trackersBlocked.sumOf { it.count },
                    colors = previewDashboardColors(),
                )
                Spacer(modifier = Modifier.height(16.dp))
                ProtectionSettingsCard(
                    title = "Enhanced Tracking Protection",
                    summary = "Strict",
                    onClick = {},
                )
                TotalTrackersFooter(
                    totalTrackersBlockedAllTime = 116,
                    trackingSinceDate = "December 30, 2026",
                )
            }
        }
    }
}

@Suppress("MagicNumber")
@Composable
@ReadOnlyComposable
private fun previewDashboardColors() = when (isSystemInDarkTheme()) {
    true -> ProtectionsDashboardColors(
        chipBackground = Color(0xFF3A3347),
        chipText = Color(0xFFE7E2EE),
        progressBar = Color(0xFFFF4757),
        gradientStart = Color(0xFF5A0A14),
        gradientEnd = Color(0xFF0E0E0E),
    )

    else -> ProtectionsDashboardColors(
        chipBackground = Color.White.copy(alpha = 0.4f),
        chipText = Color(0xFF2A2533),
        progressBar = Color(0xFFD4122A),
        gradientStart = Color(0xFFFFD9DD),
        gradientEnd = Color(0xFFF5F5F5),
    )
}

/**
 * The kinds of trackers the dashboard breaks down, used as a stable identity for telemetry.
 */
enum class TrackerCategory {
    CROSS_SITE_COOKIES,
    SOCIAL_MEDIA_TRACKERS,
    CRYPTOMINERS,
    FINGERPRINTERS,
    TRACKING_CONTENT,
}

/**
 * Represents a category of trackers with its count.
 *
 * @property icon Drawable resource ID for the category icon.
 * @property name Plural string resource ID for the category name.
 * @property count Number of trackers blocked in this category.
 * @property category Stable identity of the category, used when emitting interaction facts.
 */
data class TrackersBlockedCategory(
    @param:DrawableRes val icon: Int,
    @param:PluralsRes val name: Int,
    val count: Int,
    val category: TrackerCategory,
)
