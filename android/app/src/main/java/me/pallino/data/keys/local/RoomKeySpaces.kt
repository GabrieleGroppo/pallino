package me.pallino.data.keys.local

import me.pallino.data.SpaceId
import me.pallino.data.keys.KeySpaces
import me.pallino.data.local.RoomStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** [KeySpaces] on space_sync, where the sync keeps each space's id on the account (RoomSpaceSyncStore). */
internal class RoomKeySpaces(private val data: RoomStore) : KeySpaces {
    override fun observeOnAccount(): Flow<Map<SpaceId, String>> = data.observeSyncRows { it.observeAllSpaceSync() }
        // a space deleted here and not yet on the account, or never sent, can't be granted
        .map { rows -> rows.filter { it.remoteId != null && it.deletedAt == null }.associate { SpaceId(it.spaceId) to it.remoteId!! } }
        .distinctUntilChanged()
}
