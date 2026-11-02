package com.gabriele.pallino.data.places.local

import com.gabriele.pallino.data.DataEditor
import com.gabriele.pallino.data.local.RoomStore
import com.gabriele.pallino.data.Place
import com.gabriele.pallino.data.PlaceId
import com.gabriele.pallino.data.places.PlaceRepository
import kotlinx.coroutines.flow.Flow

/** [PlaceRepository] on the [RoomStore]. */
class RoomPlaceRepository(private val data: RoomStore) : PlaceRepository {
    override fun observePlaces(): Flow<List<Place>> = data.observe { places.toList() }
    override suspend fun add(name: String) = data.edit { addPlace(name) }
    override suspend fun rename(id: PlaceId, name: String) = data.edit { renamePlace(id, name) }
    override suspend fun delete(id: PlaceId) = data.edit { deletePlace(id) }
}
