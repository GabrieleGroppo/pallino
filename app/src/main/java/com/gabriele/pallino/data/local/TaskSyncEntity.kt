package com.gabriele.pallino.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * What this phone knows of a task on its Pallino Cloud account (version 14): note_sync without the text, since a task
 * is one unit there and its latest change wins whole. The id on the account is the task's own.
 *
 * [baseRevision] is the task's revision this phone last had, 0 for what the account never had. [updatedAt] is when it
 * last changed here, or as received (for a task from before the sync, [TaskEntity.updatedAt], or the epoch when that
 * isn't known: the account's copy wins). [pending]: a change the account hasn't got yet. [deletedAt]: deleted here,
 * kept so that the account hears of it (the row outlives the task). [raw]: its `data` as last received, so that what
 * this app doesn't know of it goes back unchanged. [who]: what the `who` of [raw] was taken as here (a person's name,
 * "me", or empty), so that a task nobody here reassigned sends its `who` back as it came, even after the member was
 * renamed or left. [error]: why the account refused it as it is (an `invalid` outcome's reason); it isn't sent again
 * until it changes.
 */
@Entity(tableName = "task_sync")
data class TaskSyncEntity(
    @PrimaryKey @ColumnInfo(name = "task_id") val taskId: String,
    @ColumnInfo(name = "base_revision") val baseRevision: Long = 0,
    @ColumnInfo(name = "updated_at") val updatedAt: String,
    @ColumnInfo(name = "deleted_at") val deletedAt: String? = null,
    val pending: Boolean = true,
    val raw: String? = null,
    val who: String? = null,
    val error: String? = null,
) {
    /** The account has had it: deleting it here has to be told. */
    val onAccount: Boolean get() = baseRevision > 0
}
