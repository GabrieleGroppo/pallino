package com.gabriele.pallino.data.spaces

import com.gabriele.pallino.data.SpaceId

/**
 * The spaces folded away in the side menu, kept on the phone: the menu opens as it was left, the app closed since or
 * not. A way of looking at the menu, not the user's data, so not in backups nor in Pallino Cloud. Writes are main-safe.
 */
interface FoldedSpacesRepository {
    /** The spaces folded away; none when none were, or they can't be read. */
    suspend fun read(): Set<SpaceId>

    /** Keeps [folded], in the place of the ones before. */
    suspend fun write(folded: Set<SpaceId>)
}
