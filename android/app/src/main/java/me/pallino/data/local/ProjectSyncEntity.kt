package me.pallino.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** Whether an icon change alone is an edit for the current account, even while offline. */
internal const val SYNC_PROJECT_ICONS = "sync_project_icons"

/**
 * Stable remote identity and the latest local change; retained through deletion and retries. [error] (version 12):
 * why the account refused the project as it is (the `reason` of an `invalid` outcome, such as `name`); it isn't sent
 * again until it changes, which clears it.
 */
@Entity(tableName = "project_sync", indices = [Index(value = ["remote_id"], unique = true)])
data class ProjectSyncEntity(
    @PrimaryKey @ColumnInfo(name = "project_id") val projectId: String,
    @ColumnInfo(name = "remote_id") val remoteId: String?,
    @ColumnInfo(name = "updated_at") val updatedAt: String,
    @ColumnInfo(name = "deleted_at") val deletedAt: String?,
    @ColumnInfo(name = "base_revision", defaultValue = "0") val baseRevision: Long = 0,
    val pending: Boolean = true,
    @ColumnInfo(defaultValue = "NULL") val error: String? = null,
)
