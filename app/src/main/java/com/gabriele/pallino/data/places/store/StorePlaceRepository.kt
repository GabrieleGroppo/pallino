package com.gabriele.pallino.data.places.store

import androidx.compose.runtime.snapshotFlow
import com.gabriele.pallino.data.AppStore
import com.gabriele.pallino.data.Place
import com.gabriele.pallino.data.PlaceId
import com.gabriele.pallino.data.places.PlaceRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/** [PlaceRepository] on the [AppStore]. */
class StorePlaceRepository(
    private val store: AppStore,
    private val main: CoroutineDispatcher = Dispatchers.Main.immediate,
) : PlaceRepository {
    override fun observePlaces(): Flow<List<Place>> = snapshotFlow { store.places.toList() }
    override suspend fun add(name: String) = withContext(main) { store.addPlace(name) }
    override suspend fun rename(id: PlaceId, name: String) = withContext(main) { store.renamePlace(id, name) }
    override suspend fun delete(id: PlaceId) = withContext(main) { store.deletePlace(id) }
}
