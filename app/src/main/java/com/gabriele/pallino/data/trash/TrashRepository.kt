package com.gabriele.pallino.data.trash

import com.gabriele.pallino.data.Trashed
import kotlinx.coroutines.flow.Flow

/** What has been deleted in the last 30 days. */
interface TrashRepository {
    /** The trash, newest first. */
    fun observeTrash(): Flow<List<Trashed>>

    /** Puts trash entry [id] back, with the links the deletion took; false when there is no such entry. */
    suspend fun restore(id: Long): Boolean

    /** Puts several entries back in one change, each in its place; returns how many came back. */
    suspend fun restore(ids: List<Long>): Int

    /** Deletes one entry for good. */
    suspend fun forget(id: Long)

    suspend fun empty()
}
