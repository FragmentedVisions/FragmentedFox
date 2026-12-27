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
import androidx.preference.PreferenceGroupAdapter
import androidx.preference.PreferenceScreen
import androidx.preference.PreferenceViewHolder
import androidx.recyclerview.widget.RecyclerView
import org.mozilla.fenix.R
import org.mozilla.fenix.settings.account.AccountAuthErrorPreference
import org.mozilla.fenix.settings.account.AccountPreference

private const val CARD_MARGIN_HORIZONTAL_DP = 12
private const val DIVIDER_INSET_START_DP = 68
private const val DIVIDER_INSET_END_DP = 28
private const val DIVIDER_ALPHA = 90

private fun isCardRow(preference: Preference?, signInKey: String): Boolean =
    preference != null && preference !is PreferenceCategory && preference.key != signInKey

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

/**
 * Adapter that styles adjacent main-Settings rows as grouped rounded cards with tinted icons.
 */
@SuppressLint("RestrictedApi")
internal class SettingsCardPreferenceAdapter(
    preferenceScreen: PreferenceScreen,
    private val signInKey: String,
) : PreferenceGroupAdapter(preferenceScreen) {

    override fun onBindViewHolder(holder: PreferenceViewHolder, position: Int) {
        super.onBindViewHolder(holder, position)
        val pref = getItem(position)
        val itemView = holder.itemView
        val context = itemView.context

        holder.isDividerAllowedAbove = false
        holder.isDividerAllowedBelow = false

        if (!isCardRow(pref, signInKey)) {
            if (pref?.key != signInKey) {
                (itemView.layoutParams as? ViewGroup.MarginLayoutParams)?.apply {
                    marginStart = 0
                    marginEnd = 0
                    itemView.layoutParams = this
                }
            }
            return
        }

        val prevIsRow = position > 0 && isCardRow(getItem(position - 1), signInKey)
        val nextIsRow = position < itemCount - 1 && isCardRow(getItem(position + 1), signInKey)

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
    private val signInKey: String,
) : RecyclerView.ItemDecoration() {

    private val insetStart = dpToPx(context, DIVIDER_INSET_START_DP).toFloat()
    private val insetEnd = dpToPx(context, DIVIDER_INSET_END_DP).toFloat()
    private val paint = Paint().apply {
        val baseColor = resolveThemeColor(context, com.google.android.material.R.attr.colorOutlineVariant)
        color = ColorUtils.setAlphaComponent(baseColor, DIVIDER_ALPHA)
        strokeWidth = context.resources.displayMetrics.density
    }

    override fun onDrawOver(c: Canvas, parent: RecyclerView, state: RecyclerView.State) {
        val adapter = parent.adapter as? PreferenceGroupAdapter ?: return
        val isRtl = parent.layoutDirection == View.LAYOUT_DIRECTION_RTL
        val left = if (isRtl) insetEnd else insetStart
        val right = parent.width - if (isRtl) insetStart else insetEnd

        for (i in 0 until parent.childCount) {
            val child = parent.getChildAt(i)
            val position = parent.getChildAdapterPosition(child)
            if (position == RecyclerView.NO_POSITION || position >= adapter.itemCount - 1) {
                continue
            }
            if (isCardRow(adapter.getItem(position), signInKey) &&
                isCardRow(adapter.getItem(position + 1), signInKey)
            ) {
                val y = child.bottom.toFloat()
                c.drawLine(left, y, right, y, paint)
            }
        }
    }
}
