package com.gabriele.pallino.data.spaces

import kotlinx.coroutines.flow.Flow

/**
 * What became of the spaces the sync found with one name. The sync can run with nobody looking, so it keeps them apart
 * and nothing mixes; the user then decides. Spaces with one id are one space, and never get here.
 */
interface SpaceConflictRepository {
    /** Those still to decide, without the ones the user changed meanwhile: a space renamed or deleted has decided. */
    fun observeConflicts(): Flow<List<SpaceNameConflict>>

    /** They stay two spaces, as they are now. */
    suspend fun keepBoth(conflict: SpaceNameConflict)

    /** What is in the renamed space moves to the kept one, and the renamed one goes to the trash. False if it couldn't. */
    suspend fun merge(conflict: SpaceNameConflict): Boolean
}
