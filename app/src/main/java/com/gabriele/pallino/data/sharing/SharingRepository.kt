package com.gabriele.pallino.data.sharing

import com.gabriele.pallino.data.SpaceId
import kotlinx.coroutines.flow.Flow

/**
 * Spaces shared between accounts of the same Pallino Cloud server. What a space is shared with is what the account
 * said at the last sync, kept on the phone: reading it needs no network. Inviting, joining, leaving and removing ask
 * the account, and sync after it, so that what changed shows here at once. Each is main-safe.
 */
interface SharingRepository {
    /** Whether this phone is signed in to a server that shares spaces; again when it changes. */
    fun observeAvailable(): Flow<Boolean>

    /** How [space] is shared, as the account last said; null for a space only on this phone (or signed out). */
    fun observeSharing(space: SpaceId): Flow<SpaceSharing?>

    /** A link that lets one account into [space], for its owner: [SharingRefusal.NotOwner] for a member. */
    suspend fun invite(space: SpaceId): SharingResult<Invitation>

    /** Where the invitation [link] leads, without accepting it. */
    suspend fun preview(link: String): SharingResult<InvitationPreview>

    /** Joins the space of the invitation [link], called [name] there (blank: the username); then syncs. */
    suspend fun accept(link: String, name: String): SharingResult<Unit>

    /**
     * Leaves [space], for a member (the owner deletes it instead): the space and what is in it go from this phone at
     * the sync that follows, as they went for whoever was removed.
     */
    suspend fun leave(space: SpaceId): SharingResult<Unit>

    /** Takes [member] out of [space], for its owner; what they wrote stays in the space. */
    suspend fun remove(space: SpaceId, member: String): SharingResult<Unit>
}
