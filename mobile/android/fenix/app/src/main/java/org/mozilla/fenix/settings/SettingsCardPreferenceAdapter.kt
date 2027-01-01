/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.settings

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import androidx.annotation.AttrRes
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.PreferenceGroup
import androidx.preference.PreferenceGroupAdapter
import androidx.preference.PreferenceScreen
import androidx.preference.PreferenceViewHolder
import androidx.recyclerview.widget.RecyclerView
import org.mozilla.fenix.R
import org.mozilla.fenix.settings.account.AccountAuthErrorPreference
import org.mozilla.fenix.settings.account.AccountPreference

private const val CARD_MARGIN_HORIZONTAL_DP = 12
private const val DIVIDER_INSET_START_WITH_ICON_DP = 68
private const val DIVIDER_INSET_START_NO_ICON_DP = 28
private const val DIVIDER_INSET_END_DP = 28
private const val DIVIDER_ALPHA = 90
private const val DEFAULT_TOP_PADDING_DP = 12
private const val DEFAULT_BOTTOM_PADDING_DP = 16

private val NON_CARD_LAYOUTS = setOf(
    R.layout.preference_divider,
    R.layout.preference_spacer,
    R.layout.tracking_protection_learn_more_preference,
)

private val NO_CHEVRON_LAYOUTS = NON_CARD_LAYOUTS + R.layout.preference_no_widget

private fun isCardRow(preference: Preference?, excludedKeys: Set<String>): Boolean =
    preference != null &&
        preference !is PreferenceCategory &&
        preference.key !in excludedKeys &&
        preference.layoutResource !in NON_CARD_LAYOUTS

private fun resolveThemeColor(context: Context, @AttrRes attrRes: Int): Int {
    val typedValue = TypedValue()
    return if (context.theme.resolveAttribute(attrRes, typedValue, true)) {
        if (typedValue.resourceId != 0) {
            ContextCompat.getColor(context, typedValue.resourceId)
        } else {
            typedValue.data
        }
    } else {
        0
    }
}

private fun dpToPx(context: Context, dp: Int): Int =
    (dp * context.resources.displayMetrics.density).toInt()

private fun normalizeCardCategories(group: PreferenceGroup) {
    for (i in 0 until group.preferenceCount) {
        val pref = group.getPreference(i)
        if (pref is PreferenceCategory) {
            if (!pref.title.isNullOrEmpty()) {
                pref.layoutResource = R.layout.settings_category_header
            }
            normalizeCardCategories(pref)
        } else if (pref is PreferenceGroup) {
            normalizeCardCategories(pref)
        }
    }
}

private fun attachNavigationChevrons(
    group: PreferenceGroup,
    excludedKeys: Set<String>,
    attachChevrons: Boolean,
    chevronKeys: Set<String>?,
) {
    for (i in 0 until group.preferenceCount) {
        val pref = group.getPreference(i)
        if (pref is PreferenceGroup) {
            attachNavigationChevrons(pref, excludedKeys, attachChevrons, chevronKeys)
        } else if (
            pref.javaClass == Preference::class.java &&
            pref.isSelectable &&
            pref.isEnabled &&
            pref.key !in excludedKeys &&
            pref.widgetLayoutResource == 0 &&
            pref.layoutResource !in NO_CHEVRON_LAYOUTS &&
            (attachChevrons || (chevronKeys != null && pref.key in chevronKeys))
        ) {
            pref.widgetLayoutResource = R.layout.preference_chevron_widget
        }
    }
}

/**
 * Normalizes titled category headers and optionally attaches navigation chevrons for card-styled settings screens.
 */
internal fun PreferenceFragmentCompat.prepareSettingsCardPreferences(
    excludedKeys: Set<String> = emptySet(),
    attachChevrons: Boolean = false,
    chevronKeys: Set<String>? = null,
) {
    normalizeCardCategories(preferenceScreen)
    if (attachChevrons || !chevronKeys.isNullOrEmpty()) {
        attachNavigationChevrons(preferenceScreen, excludedKeys, attachChevrons, chevronKeys)
    }
}

/**
 * Removes default preference dividers, applies list padding, and attaches [SettingsCardDividerDecoration].
 */
internal fun PreferenceFragmentCompat.applySettingsCardListStyle(
    excludedKeys: Set<String> = emptySet(),
    topPaddingDp: Int = DEFAULT_TOP_PADDING_DP,
    bottomPaddingDp: Int = DEFAULT_BOTTOM_PADDING_DP,
) {
    setDivider(null)
    setDividerHeight(0)
    listView?.apply {
        val topPadding = dpToPx(context, topPaddingDp)
        val bottomPadding = dpToPx(context, bottomPaddingDp)
        clipToPadding = false
        setPadding(paddingLeft, topPadding, paddingRight, bottomPadding)
        addItemDecoration(
            SettingsCardDividerDecoration(
                requireContext(),
                excludedKeys,
            ),
        )
    }
}

/**
 * Adapter that styles adjacent Settings rows as grouped rounded cards with tinted icons.
 */
@SuppressLint("RestrictedApi")
internal class SettingsCardPreferenceAdapter(
    preferenceScreen: PreferenceScreen,
    private val excludedKeys: Set<String> = emptySet(),
) : PreferenceGroupAdapter(preferenceScreen) {

    override fun onBindViewHolder(holder: PreferenceViewHolder, position: Int) {
        super.onBindViewHolder(holder, position)
        val pref = getItem(position)
        val itemView = holder.itemView
        val context = itemView.context

        holder.isDividerAllowedAbove = false
        holder.isDividerAllowedBelow = false

        if (!isCardRow(pref, excludedKeys)) {
            if (pref?.key !in excludedKeys && pref?.layoutResource !in NON_CARD_LAYOUTS) {
                (itemView.layoutParams as? ViewGroup.MarginLayoutParams)?.apply {
                    marginStart = 0
                    marginEnd = 0
                    itemView.layoutParams = this
                }
            }
            return
        }

        val prevIsRow = position > 0 && isCardRow(getItem(position - 1), excludedKeys)
        val nextIsRow = position < itemCount - 1 && isCardRow(getItem(position + 1), excludedKeys)

        val backgroundRes = when {
            prevIsRow && nextIsRow -> R.drawable.settings_card_middle
            prevIsRow -> R.drawable.settings_card_bottom
            nextIsRow -> R.drawable.settings_card_top
            else -> R.drawable.settings_card_single
        }
        itemView.setBackgroundResource(backgroundRes)

        val horizontalMargin = dpToPx(context, CARD_MARGIN_HORIZONTAL_DP)
        (itemView.layoutParams as? ViewGroup.MarginLayoutParams)?.apply {
            marginStart = horizontalMargin
            marginEnd = horizontalMargin
            topMargin = 0
            bottomMargin = 0
            itemView.layoutParams = this
        }

        if (pref !is AccountPreference && pref !is AccountAuthErrorPreference) {
            val iconTint = resolveThemeColor(context, com.google.android.material.R.attr.colorOnSurfaceVariant)
            if (iconTint != 0) {
                (holder.findViewById(android.R.id.icon) as? ImageView)?.setColorFilter(iconTint)
            }
        }
    }
}

/**
 * Draws inset hairline dividers between adjacent rows within the same Settings card group.
 */
@SuppressLint("RestrictedApi")
internal class SettingsCardDividerDecoration(
    context: Context,
    private val excludedKeys: Set<String> = emptySet(),
) : RecyclerView.ItemDecoration() {

    private val insetStartWithIcon = dpToPx(context, DIVIDER_INSET_START_WITH_ICON_DP).toFloat()
    private val insetStartNoIcon = dpToPx(context, DIVIDER_INSET_START_NO_ICON_DP).toFloat()
    private val insetEnd = dpToPx(context, DIVIDER_INSET_END_DP).toFloat()
    private val paint = Paint().apply {
        val baseColor = resolveThemeColor(context, com.google.android.material.R.attr.colorOutlineVariant)
        color = ColorUtils.setAlphaComponent(baseColor, DIVIDER_ALPHA)
        strokeWidth = context.resources.displayMetrics.density
    }

    override fun onDrawOver(c: Canvas, parent: RecyclerView, state: RecyclerView.State) {
        val adapter = parent.adapter as? PreferenceGroupAdapter ?: return
        val isRtl = parent.layoutDirection == View.LAYOUT_DIRECTION_RTL

        for (i in 0 until parent.childCount) {
            val child = parent.getChildAt(i)
            val position = parent.getChildAdapterPosition(child)
            if (position == RecyclerView.NO_POSITION || position >= adapter.itemCount - 1) {
                continue
            }
            val currentItem = adapter.getItem(position)
            if (isCardRow(currentItem, excludedKeys) &&
                isCardRow(adapter.getItem(position + 1), excludedKeys)
            ) {
                val startInset = if (currentItem?.icon != null) insetStartWithIcon else insetStartNoIcon
                val left = if (isRtl) insetEnd else startInset
                val right = parent.width - if (isRtl) startInset else insetEnd
                val y = child.bottom.toFloat()
                c.drawLine(left, y, right, y, paint)
            }
        }
    }
}
