package com.gabriele.pallino.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** Stable remote identity and the latest local change; retained through deletion and retries. */
@Entity(tableName = "project_sync", indices = [Index(value = ["remote_id"], unique = true)])
data class ProjectSyncEntity(
    @PrimaryKey @ColumnInfo(name = "project_id") val projectId: String,
    @ColumnInfo(name = "remote_id") val remoteId: String?,
    @ColumnInfo(name = "updated_at") val updatedAt: String,
    @ColumnInfo(name = "deleted_at") val deletedAt: String?,
    @ColumnInfo(name = "base_revision", defaultValue = "0") val baseRevision: Long = 0,
    val pending: Boolean = true,
)
