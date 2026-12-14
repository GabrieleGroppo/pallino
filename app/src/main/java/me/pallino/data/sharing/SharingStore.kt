package me.pallino.data.sharing

import me.pallino.data.SpaceId
import kotlinx.coroutines.flow.Flow

/** How the spaces here are shared, as the last sync left it on the phone (data/sharing/local keeps it). */
internal interface SharingStore {
    /** [space]'s, or null while it isn't on the account. */
    fun observeSharing(space: SpaceId): Flow<SpaceSharing?>

    /** [space]'s id on the account and how it is shared, or null while it isn't there. */
    suspend fun sharing(space: SpaceId): Pair<String, SpaceSharing>?
}
