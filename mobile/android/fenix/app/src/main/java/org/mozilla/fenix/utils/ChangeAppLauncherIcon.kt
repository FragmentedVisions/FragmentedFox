/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.utils

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.annotation.VisibleForTesting
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import mozilla.components.concept.base.crash.CrashReporting
import mozilla.components.support.base.log.logger.Logger

private val logger = Logger("ChangeAppLauncherIcon")

/**
 * Updates the app launcher icon with the provided alternative alias.
 *
 * @param packageManager responsible for enabled/disabled state of the aliases.
 * @param shortcutManager A wrapper for [ShortcutInfoCompat].
 * @param shortcutInfo A helper class for updating [ShortcutInfoCompat].
 * @param appAlias The currently used app alias.
 * @param newAppAlias The app alias we are updating to.
 * @param crashReporter An instance of [CrashReporting] to record expected caught exceptions during
 * shortcuts update.
 * @param allAliases Optional list of all launcher aliases so any stale enabled aliases are disabled.
 * @param updateShortcuts A function that attempts to update the pinned shortcuts to use the [newAppAlias].
 *
 * @returns `true` if the app icon was successfully updated, otherwise `false`
 */
fun changeAppLauncherIcon(
    packageManager: PackageManager,
    shortcutManager: ShortcutManagerWrapper,
    shortcutInfo: ShortcutsUpdater,
    appAlias: ComponentName,
    newAppAlias: ComponentName,
    crashReporter: CrashReporting,
    allAliases: List<ComponentName> = emptyList(),
    updateShortcuts: (ShortcutManagerWrapper, ShortcutsUpdater, ComponentName, CrashReporting) -> Boolean =
        ::updateShortcutsComponentName,
): Boolean {
    if (appAlias == newAppAlias) {
        return true
    }

    if (!newAppAlias.setEnabledStateTo(packageManager, true, crashReporter)) {
        return false
    }

    val updated = updateShortcuts(shortcutManager, shortcutInfo, newAppAlias, crashReporter)
    if (updated) {
        logger.info("Successfully attempted to update the app icon to the alternative.")
        appAlias.setEnabledStateTo(packageManager, false, crashReporter)
        allAliases
            .filter { it != newAppAlias && it != appAlias }
            .forEach { it.setEnabledStateTo(packageManager, false, crashReporter) }
    } else {
        logger.warn("Failed to attempt to update the app icon.")
        // If we can't successfully update the user shortcuts, then re-disable the app alias component.
        newAppAlias.setEnabledStateTo(packageManager, false, crashReporter)
    }
    return updated
}

private fun ComponentName.setEnabledStateTo(
    packageManager: PackageManager,
    enabled: Boolean,
    crashReporter: CrashReporting,
): Boolean {
    val newState = if (enabled) {
        PackageManager.COMPONENT_ENABLED_STATE_ENABLED
    } else {
        PackageManager.COMPONENT_ENABLED_STATE_DISABLED
    }

    return try {
        packageManager.setComponentEnabledSetting(
            this,
            newState,
            PackageManager.DONT_KILL_APP,
        )
        true
    } catch (e: IllegalArgumentException) {
        crashReporter.submitCaughtException(e)
        logger.warn("Failed to update component enabled state for $this", e)
        false
    } catch (e: SecurityException) {
        crashReporter.submitCaughtException(e)
        logger.warn("Not allowed to update component enabled state for $this", e)
        false
    }
}

/**
 * Attempt to update the device's existing shortcuts to the given [targetAlias] state.
 *
 * @return whether updating the shortcuts to the app alias was successful.
 */
@VisibleForTesting
internal fun updateShortcutsComponentName(
    shortcutManager: ShortcutManagerWrapper,
    shortcutInfo: ShortcutsUpdater,
    targetAlias: ComponentName,
    crashReporter: CrashReporting,
): Boolean {
    val currentPinnedShortcuts = try {
        shortcutManager.getPinnedShortcuts()
    } catch (e: IllegalStateException) {
        crashReporter.submitCaughtException(e)
        logger.warn("Failed to retrieve the current Firefox pinned shortcuts", e)
        return false
    }

    val mutableShortcuts = currentPinnedShortcuts.filter { !it.isImmutable }
    val updatedPinnedShortcuts = shortcutInfo.buildUpdatedShortcuts(mutableShortcuts, targetAlias)
    if (updatedPinnedShortcuts.isEmpty()) {
        return true
    }

    return try {
        shortcutManager.updateShortcuts(updatedPinnedShortcuts)
        true
    } catch (e: IllegalArgumentException) {
        crashReporter.submitCaughtException(e)
        logger.warn("Failed to update the given Firefox shortcuts: $updatedPinnedShortcuts", e)
        false
    }
}

/**
 * Wrapper to safely access some features in [ShortcutManagerCompat].
 */
interface ShortcutManagerWrapper {
    /**
     * @return a list of the current pinned shortcuts for Firefox.
     *
     * @throws IllegalStateException when the user is locked
     */
    fun getPinnedShortcuts(): List<ShortcutInfoCompat>

    /**
     * Update all existing Firefox shortcuts to the given [updatedShortcuts].
     *
     * @throws IllegalArgumentException if trying to update immutable shortcuts.
     */
    fun updateShortcuts(updatedShortcuts: List<ShortcutInfoCompat>)
}

/**
 * Implementation of [ShortcutManagerWrapper] that uses [ShortcutManagerCompat].
 */
class ShortcutManagerWrapperDefault(private val context: Context) : ShortcutManagerWrapper {
    override fun getPinnedShortcuts(): List<ShortcutInfoCompat> =
        ShortcutManagerCompat.getShortcuts(context, ShortcutManagerCompat.FLAG_MATCH_PINNED)

    override fun updateShortcuts(updatedShortcuts: List<ShortcutInfoCompat>) {
        ShortcutManagerCompat.updateShortcuts(context, updatedShortcuts)
    }
}

/**
 * A helper class for updating [ShortcutInfoCompat].
 */
interface ShortcutsUpdater {
    /**
     * @return a list of shortcuts for Firefox updated with the provided alternative alias.
     */
    fun buildUpdatedShortcuts(
        shortcuts: List<ShortcutInfoCompat>,
        alternativeAppAlias: ComponentName,
    ): List<ShortcutInfoCompat>
}

/**
 * A default implementation of [ShortcutsUpdater].
 */
class ShortcutsUpdaterDefault(
    private val context: Context,
) : ShortcutsUpdater {
    override fun buildUpdatedShortcuts(
        shortcuts: List<ShortcutInfoCompat>,
        alternativeAppAlias: ComponentName,
    ): List<ShortcutInfoCompat> {
        return shortcuts
            .filter { !it.isImmutable }
            .mapNotNull { updateShortcutComponentName(it, alternativeAppAlias) }
    }

    private fun updateShortcutComponentName(
        originalShortcut: ShortcutInfoCompat,
        alternativeAppAlias: ComponentName,
    ): ShortcutInfoCompat? {
        with(originalShortcut) {
            if (shortLabel.isBlank() || intents.isEmpty()) {
                return null
            }
            val builder = ShortcutInfoCompat.Builder(context, id)
                .setShortLabel(shortLabel)
                .setIntents(intents)
                .setActivity(alternativeAppAlias) // this links the shortcut to the new component name.

            longLabel?.let { builder.setLongLabel(it) }

            return builder.build()
        }
    }
}
