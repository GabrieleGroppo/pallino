package com.gabriele.pallino.data.places

import com.gabriele.pallino.data.Place
import kotlinx.coroutines.flow.Flow

/** The places the user goes often ("Home", "Main library"), which tasks name with "at …". */
interface PlaceRepository {
    fun observePlaces(): Flow<List<Place>>
}
