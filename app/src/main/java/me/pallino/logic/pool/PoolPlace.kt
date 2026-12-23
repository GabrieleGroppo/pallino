package me.pallino.logic.pool

import me.pallino.data.SpaceId

/** Where one is in the pool: all of it, a [space], a [tag] (its key), or a tag in a space. */
data class PoolPlace(val space: SpaceId? = null, val tag: String? = null) {
    val isAll: Boolean get() = space == null && tag == null

    /** One step out: from a tag to its space, from there to everything. */
    fun out(): PoolPlace = if (tag != null) PoolPlace(space) else PoolPlace()
}
