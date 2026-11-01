package com.gabriele.pallino.data.places.store

import androidx.compose.runtime.snapshotFlow
import com.gabriele.pallino.data.AppStore
import com.gabriele.pallino.data.Place
import com.gabriele.pallino.data.places.PlaceRepository
import kotlinx.coroutines.flow.Flow

/** [PlaceRepository] on the [AppStore]. */
class StorePlaceRepository(private val store: AppStore) : PlaceRepository {
    override fun observePlaces(): Flow<List<Place>> = snapshotFlow { store.places.toList() }
}
