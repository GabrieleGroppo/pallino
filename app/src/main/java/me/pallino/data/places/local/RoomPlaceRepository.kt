package me.pallino.data.places.local

import me.pallino.data.DataEditor
import me.pallino.data.local.RoomStore
import me.pallino.data.Place
import me.pallino.data.PlaceId
import me.pallino.data.places.PlaceRepository
import kotlinx.coroutines.flow.Flow

/** [PlaceRepository] on the [RoomStore]. */
class RoomPlaceRepository(private val data: RoomStore) : PlaceRepository {
    override fun observePlaces(): Flow<List<Place>> = data.observe { places.toList() }
    override suspend fun add(name: String) = data.edit { addPlace(name) }
    override suspend fun rename(id: PlaceId, name: String) = data.edit { renamePlace(id, name) }
    override suspend fun delete(id: PlaceId) = data.edit { deletePlace(id) }
}
