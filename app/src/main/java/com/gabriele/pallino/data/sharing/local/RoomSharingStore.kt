package com.gabriele.pallino.data.sharing.local

import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.local.RoomStore
import com.gabriele.pallino.data.local.SpaceMembersCodec
import com.gabriele.pallino.data.local.SpaceSyncEntity
import com.gabriele.pallino.data.sharing.SharingStore
import com.gabriele.pallino.data.sharing.SpaceMember
import com.gabriele.pallino.data.sharing.SpaceRole
import com.gabriele.pallino.data.sharing.SpaceSharing
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** [SharingStore] on space_sync, where the sync keeps each space's role and members (RoomSpaceSyncStore). */
internal class RoomSharingStore(private val data: RoomStore) : SharingStore {
    override fun observeSharing(space: SpaceId): Flow<SpaceSharing?> = data.observeSpaceSync(space.value).map { it?.sharing() }.distinctUntilChanged()

    override suspend fun sharing(space: SpaceId): Pair<String, SpaceSharing>? =
        data.spaceSync(space.value)?.let { row -> row.sharing()?.let { row.remoteId!! to it } }

    private fun SpaceSyncEntity.sharing(): SpaceSharing? {
        if (remoteId == null || deletedAt != null) return null
        val members = SpaceMembersCodec.read(members).filter { it.role != SpaceMembersCodec.LEFT }.map { SpaceMember(it.id, it.name, roleOf(it.role)) }
        return SpaceSharing(roleOf(role), membershipId, owner, members)
    }

    private fun roleOf(role: String) = if (role == "member") SpaceRole.Member else SpaceRole.Owner
}
