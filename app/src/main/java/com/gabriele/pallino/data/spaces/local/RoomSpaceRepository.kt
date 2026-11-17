package com.gabriele.pallino.data.spaces.local

import com.gabriele.pallino.data.DataEditor
import com.gabriele.pallino.data.local.RoomStore
import com.gabriele.pallino.data.RemovedPerson
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.spaces.AddSpaceResult
import com.gabriele.pallino.data.spaces.MAX_SPACES
import com.gabriele.pallino.data.spaces.SpaceRepository
import kotlinx.coroutines.flow.Flow

/** [SpaceRepository] on the spaces the [RoomStore] keeps. */
class RoomSpaceRepository(private val data: RoomStore) : SpaceRepository {
    override fun observeSpaces(): Flow<List<Space>> = data.observe { spaces.toList() }
    override suspend fun getSpaces(): List<Space> = data.get { spaces.toList() }
    // counted in the same transaction as the add, so two at once can't make a sixth
    override suspend fun add(name: String, palette: Int) = data.edit {
        if (spaces.size >= MAX_SPACES) AddSpaceResult.Full else AddSpaceResult.Added(addSpace(name, palette))
    }
    override suspend fun update(space: Space) = data.edit { updateSpace(space.id, space) }
    override suspend fun move(from: Int, to: Int) = data.edit { moveSpace(from, to) }
    // a space another account shares here is left, not deleted: its projects would go for everyone in it
    override suspend fun delete(id: SpaceId, moveTo: SpaceId?) = data.editWithSync { editor, dao ->
        val shared = dao.spaceSync(id.value)?.let { it.role == "member" && it.deletedAt == null } == true
        if (!shared && editor.deleteSpace(id, moveTo)) editor.trash.first().id else null
    }
    override suspend fun addPerson(space: SpaceId, name: String, role: String) = data.edit { addPerson(space, name, role) }
    override suspend fun editPerson(space: SpaceId, old: String, name: String, role: String) =
        data.edit { editPerson(space, old, name, role) }
    override suspend fun removePerson(space: SpaceId, name: String) = data.edit { removePerson(space, name) }
    override suspend fun restorePerson(removed: RemovedPerson) = data.edit { restorePerson(removed) }
}
