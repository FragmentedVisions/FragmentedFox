/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package mozilla.components.lib.crash.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Database entry describing a crash report that was stored for a crash.
 */
@Entity(
    tableName = "reports",
)
internal data class ReportEntity(
    /**
     * Database internal primary key of the entry.
     */
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    var id: Long? = null,
    /**
     * UUID of the crash that was reported.
     */
    @ColumnInfo(name = "crash_uuid")
    var crashUuid: String,
    /**
     * Id of the service associated with this crash report.
     */
    @ColumnInfo(name = "service_id")
    var serviceId: String,
    /**
     * Id of the crash report.
     */
    @ColumnInfo(name = "report_id")
    var reportId: String,
)
