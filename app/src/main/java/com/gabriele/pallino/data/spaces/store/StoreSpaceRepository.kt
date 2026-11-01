package com.gabriele.pallino.data.spaces.store

import androidx.compose.runtime.snapshotFlow
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.Spaces
import com.gabriele.pallino.data.spaces.SpaceRepository
import kotlinx.coroutines.flow.Flow

/** [SpaceRepository] on the spaces the [com.gabriele.pallino.data.AppStore] keeps. */
class StoreSpaceRepository : SpaceRepository {
    override fun observeSpaces(): Flow<List<Space>> = snapshotFlow { Spaces.toList() }
}
