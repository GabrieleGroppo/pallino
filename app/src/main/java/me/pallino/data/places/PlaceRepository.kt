package me.pallino.data.places

import me.pallino.data.Place
import me.pallino.data.PlaceId
import kotlinx.coroutines.flow.Flow

/** The places the user goes often ("Home", "Main library"), which tasks name with "at …". */
interface PlaceRepository {
    fun observePlaces(): Flow<List<Place>>

    /** Adds a place; false if the name is empty or already there. */
    suspend fun add(name: String): Boolean

    suspend fun rename(id: PlaceId, name: String)

    /** Forgets a place; tasks keep the name they were saved with. */
    suspend fun delete(id: PlaceId)
}
