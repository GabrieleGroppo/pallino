package com.gabriele.pallino.data.spaces

import com.gabriele.pallino.data.Space
import kotlinx.coroutines.flow.Flow

/** The spaces and their people. Grows with the screens that move to it. */
interface SpaceRepository {
    /** The spaces in their order; emits again after every change. */
    fun observeSpaces(): Flow<List<Space>>
}
