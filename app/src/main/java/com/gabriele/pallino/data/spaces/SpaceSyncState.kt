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
    val owned: Boolean = true)

internal data class RemoteDeletion(val id: String, val deletedAt: Instant)

/** The account's spaces after a sync: live ones, deletions, and ids that are another account's. */
internal data class RemoteSpaces(val spaces: List<RemoteSpace>, val deleted: List<RemoteDeletion>, val rejected: Set<String>)
