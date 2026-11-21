package com.gabriele.pallino.data.spaces

import com.gabriele.pallino.data.SpaceId
import java.time.Instant

/*
 * The spaces as the sync with Pallino Cloud sees them, on each side. Only the data layer uses them: the local view
 * (data/spaces/local), the account's (data/spaces/remote) and the rules that bring them in step (SpaceMerge).
 */

/**
 * A space here: its synced fields, its id on the account ([remoteId], null until it has one), when they last changed.
 * [empty]: nothing in it (tasks, notes, projects, people, a prompt), so nothing would mix were it to become another.
 */
internal data class LocalSpace(
    val id: SpaceId,
    val name: String,
    val palette: Int,
    val prompt: String,
    val remoteId: String?,
    val updatedAt: Instant,
    val empty: Boolean = false,
    /** Changed here since the account last had it (or never sent): what a sync of protocol 2 sends. */
    val pending: Boolean = true,
)

/** A space deleted here that the account had; [pending] until the account has heard of it. */
internal data class LocalDeletion(val id: SpaceId, val remoteId: String, val deletedAt: Instant, val pending: Boolean)

/** The spaces here for the account [account] ("server|email") they were last in step with, or null. */
internal data class LocalSpaces(val account: String?, val spaces: List<LocalSpace>, val deleted: List<LocalDeletion>)

/**
 * A space as the account has it. [owned]: this account is its owner. One shared by another account (a member's) is
 * the owner's to rename: what this phone sends of it the account ignores.
 */
internal data class RemoteSpace(val id: String, val name: String, val palette: Int, val prompt: String, val updatedAt: Instant,
    val owned: Boolean = true, val sharing: RemoteSharing? = null)

/**
 * How the account shares a space (protocol 2): this account's [membershipId], the [owner]'s username, everyone in it
 * (membership, name, role). Null from a server that doesn't share.
 */
internal data class RemoteSharing(val membershipId: String?, val owner: String?, val members: List<RemoteMember>)

internal data class RemoteMember(val id: String, val name: String, val role: String)

/**
 * A space gone for this account. [reason] (shared spaces): `deleted` by its owner (or before reasons), or this
 * account `removed` from it by the owner, or it `left`: then the space is still there for the others, and this
 * account has lost it with what is in it.
 */
internal data class RemoteDeletion(val id: String, val deletedAt: Instant, val reason: String = "deleted") {
    val lostAccess: Boolean get() = reason == "removed" || reason == "left"
}

/** The account's spaces after a sync: live ones, deletions, and ids that are another account's. */
internal data class RemoteSpaces(val spaces: List<RemoteSpace>, val deleted: List<RemoteDeletion>, val rejected: Set<String>)
