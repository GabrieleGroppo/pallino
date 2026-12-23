package me.pallino.logic.pool

import me.pallino.data.SpaceId

/** What the pool shows: all of it, or the page of a [space]; of either, only what is under a [tag] (its key) when one is chosen. */
data class PoolPlace(val space: SpaceId? = null, val tag: String? = null) {
    val isAll: Boolean get() = space == null && tag == null

    /** One step out: the tag taken off first, then from the space to everything. */
    fun out(): PoolPlace = if (tag != null) PoolPlace(space) else PoolPlace()
}
