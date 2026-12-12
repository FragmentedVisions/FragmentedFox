/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package mozilla.components.lib.crash.ui

import mozilla.components.lib.crash.db.CrashWithReports

/**
 * Data class representing a Crash for the UI layer.
 * @property uuid the id of the crash.
 * @property stacktrace The stacktrace of the crash (if this crash was caused by an exception/throwable):
 * otherwise a string describing the type of crash.
 * @property createdAt Timestamp (in milliseconds) of when the crash happened.
 */
internal data class DisplayableCrash(
    val uuid: String,
    val stacktrace: String,
    val createdAt: Long,
) {
    override fun toString() = StringBuilder().apply {
        append(uuid)
        appendLine()
        append(stacktrace.lines().first())
        appendLine()
        append("----")
        appendLine()
        append(stacktrace)
        appendLine()
    }.toString()
}

internal fun CrashWithReports.toCrash() = DisplayableCrash(
    crash.uuid,
    crash.stacktrace,
    crash.createdAt,
)
