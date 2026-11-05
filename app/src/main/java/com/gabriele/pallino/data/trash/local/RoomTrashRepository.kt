package com.gabriele.pallino.data.trash.local

import com.gabriele.pallino.data.DataEditor
import com.gabriele.pallino.data.local.RoomStore
import com.gabriele.pallino.data.Trashed
import com.gabriele.pallino.data.trash.TrashRepository
import kotlinx.coroutines.flow.Flow

/** [TrashRepository] on the [RoomStore]. */
class RoomTrashRepository(private val data: RoomStore) : TrashRepository {
    override fun observeTrash(): Flow<List<Trashed>> = data.observe { trash.toList() }
    override suspend fun restore(id: Long) = data.edit { restore(id) }
    override suspend fun restore(ids: List<Long>) = data.edit { restoreAll(ids) }
    override suspend fun forget(id: Long) = data.edit { forget(id) }
    override suspend fun empty() = data.edit { emptyTrash() }
}
