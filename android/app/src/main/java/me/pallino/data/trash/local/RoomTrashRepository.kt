package me.pallino.data.trash.local

import me.pallino.data.DataEditor
import me.pallino.data.local.RoomStore
import me.pallino.data.Trashed
import me.pallino.data.trash.TrashRepository
import kotlinx.coroutines.flow.Flow

/** [TrashRepository] on the [RoomStore]. */
class RoomTrashRepository(private val data: RoomStore) : TrashRepository {
    override fun observeTrash(): Flow<List<Trashed>> = data.observe { trash.toList() }
    override suspend fun restore(id: Long) = data.edit { restore(id) }
    override suspend fun restore(ids: List<Long>) = data.edit { restoreAll(ids) }
    override suspend fun forget(id: Long) = data.edit { forget(id) }
    override suspend fun empty() = data.edit { emptyTrash() }
}
