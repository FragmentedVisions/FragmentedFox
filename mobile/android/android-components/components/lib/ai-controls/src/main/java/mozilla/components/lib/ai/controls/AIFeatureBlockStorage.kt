/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package mozilla.components.lib.ai.controls

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.IOException
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import mozilla.components.support.base.log.logger.Logger

/**
 * A storage API for features that can be controlled by the global AI toggle.
 */
interface AIFeatureBlockStorage {
    val isBlocked: Flow<Boolean>

    /**
     * Update the blocked state with [isBlocked].
     */
    suspend fun setBlocked(isBlocked: Boolean)

    companion object {
        /**
         * Creates a simple in-memory implementation of [AIFeatureBlockStorage] for use in tests or previews.
         */
        fun inMemory(initialBlocked: Boolean = false): AIFeatureBlockStorage =
            InMemoryAiFeatureBlockStorage(initialBlocked)
    }
}

private class InMemoryAiFeatureBlockStorage(initialBlocked: Boolean) : AIFeatureBlockStorage {
    private val _isBlocked = MutableStateFlow(initialBlocked)
    override val isBlocked: Flow<Boolean> = _isBlocked

    override suspend fun setBlocked(isBlocked: Boolean) {
        _isBlocked.value = isBlocked
    }
}

/**
 * The data source for [AIFeatureBlockStorage].
 */
fun AIFeatureBlockStorage.Companion.dataStore(context: Context): AIFeatureBlockStorage =
    DataStoreBackedAIFeatureBlockStorage(context.dataStore)

internal class DataStoreBackedAIFeatureBlockStorage(
    private val dataStore: DataStore<Preferences>,
) : AIFeatureBlockStorage {
    private val logger = Logger("AIFeatureBlockStorage")
    private val isBlockedKey = booleanPreferencesKey("is_blocked_key")

    override val isBlocked: Flow<Boolean>
        get() = dataStore.data
            .catch { exception ->
                if (exception is IOException) {
                    logger.error("Error reading AI feature block preferences", exception)
                    emit(emptyPreferences())
                } else {
                    throw exception
                }
            }
            .map { preferences ->
                preferences[isBlockedKey] ?: false
            }

    override suspend fun setBlocked(isBlocked: Boolean) {
        try {
            dataStore.updateData {
                it.toMutablePreferences().also { preferences ->
                    preferences[isBlockedKey] = isBlocked
                }
            }
        } catch (exception: IOException) {
            logger.error("Error writing AI feature block preferences", exception)
        }
    }
}

private val Context.dataStore by preferencesDataStore(
    name = "ai_feature_block_storage",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)
