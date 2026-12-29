/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.search

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import mozilla.components.concept.ai.controls.AIControllableFeature
import mozilla.components.concept.ai.controls.AIFeatureMetadata
import mozilla.components.concept.ai.controls.AIFeatureState
import org.mozilla.fenix.R
import org.mozilla.fenix.utils.Settings
import org.mozilla.gecko.search.SearchWidgetProvider
import mozilla.components.ui.icons.R as iconsR

/**
 * The AI Controls feature settings for voice search.
 */
class VoiceSearchAIControlFeature(
    private val settings: Settings,
    private val onUpdateWidget: () -> Unit,
) : AIControllableFeature, AIFeatureMetadata by Companion {
    override val featureState: Flow<AIFeatureState> = callbackFlow {
        val currentState = {
            if (settings.shouldShowVoiceSearch) AIFeatureState.Enabled else AIFeatureState.Disabled
        }
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null || key == PREF_KEY_SHOW_VOICE_SEARCH) {
                trySend(currentState())
            }
        }
        settings.preferences.registerOnSharedPreferenceChangeListener(listener)
        trySend(currentState())
        awaitClose {
            settings.preferences.unregisterOnSharedPreferenceChangeListener(listener)
        }
    }

    override suspend fun set(enabled: Boolean) {
        settings.shouldShowVoiceSearch = enabled
        onUpdateWidget()
    }

    companion object : AIFeatureMetadata {
        private const val PREF_KEY_SHOW_VOICE_SEARCH = "pref_key_show_voice_search"

        override val id: AIFeatureMetadata.FeatureId = AIFeatureMetadata.FeatureId("voiceSearch")
        override val description: AIFeatureMetadata.Description = AIFeatureMetadata.Description(
            titleRes = R.string.ai_controls_voice_search_title,
            descriptionRes = R.string.ai_controls_voice_search_description,
            iconRes = iconsR.drawable.mozac_ic_microphone_24,
        )

        /**
         * Updates the search widget.
         */
        fun updateWidget(context: Context) {
            val appWidgetManager = AppWidgetManager.getInstance(context)
            SearchWidgetProvider.updateAllWidgets(context, appWidgetManager)
        }
    }
}
