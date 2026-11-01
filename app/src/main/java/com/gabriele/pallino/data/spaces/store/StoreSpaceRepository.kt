package com.gabriele.pallino.data.spaces.store

import androidx.compose.runtime.snapshotFlow
import com.gabriele.pallino.data.AppStore
import com.gabriele.pallino.data.RemovedPerson
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.Spaces
import com.gabriele.pallino.data.spaces.SpaceRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/** [SpaceRepository] on the spaces the [AppStore] keeps. */
class StoreSpaceRepository(
    private val store: AppStore,
    private val main: CoroutineDispatcher = Dispatchers.Main.immediate,
) : SpaceRepository {
    override fun observeSpaces(): Flow<List<Space>> = snapshotFlow { Spaces.toList() }
    override suspend fun add(name: String, palette: Int) = withContext(main) { store.addSpace(name, palette) }
    override suspend fun update(space: Space) = withContext(main) { store.updateSpace(space.id, space) }
    override suspend fun move(from: Int, to: Int) = withContext(main) { store.moveSpace(from, to) }
    override suspend fun delete(id: SpaceId, moveTo: SpaceId?) = withContext(main) { if (store.deleteSpace(id, moveTo)) store.trash.first().id else null }
    override suspend fun addPerson(space: SpaceId, name: String, role: String) = withContext(main) { store.addPerson(space, name, role) }
    override suspend fun editPerson(space: SpaceId, old: String, name: String, role: String) =
        withContext(main) { store.editPerson(space, old, name, role) }
    override suspend fun removePerson(space: SpaceId, name: String) = withContext(main) { store.removePerson(space, name) }
    override suspend fun restorePerson(removed: RemovedPerson) = withContext(main) { store.restorePerson(removed) }
}
