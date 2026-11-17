package com.gabriele.pallino.data.sync

import com.gabriele.pallino.data.spaces.LocalDeletion
import com.gabriele.pallino.data.spaces.LocalSpace
import com.gabriele.pallino.data.spaces.RemoteSpaces

/*
 * One exchange of the content sync with the Pallino Cloud account, as the data layer sees it: what goes (SyncRequest)
 * and what comes back (SyncDelta). The engine, the store (data/sync/local) and the API (data/sync/remote) share
 * these; how they travel is the API's own (SyncDtos). Times are ISO-8601 text, as the account sends and compares them.
 */

/** A project here, created or changed since the account last saw it; [baseRevision] is the one it was changed from. */
internal data class ProjectWrite(val id: String, val spaceId: String, val name: String, val updatedAt: String, val baseRevision: Long)

/** A project deleted here that the account may still have. */
internal data class ProjectRemoval(val id: String, val deletedAt: String, val baseRevision: Long)

/**
 * What a sync sends: where this phone has reached ([since]), its changes to the projects, its spaces (those with an
 * id on the account) and the space deletions the account hasn't heard of. [page] goes on a round the account gave in
 * pages (protocol 2): the [SyncDelta.page] of the answer before, with the same [since].
 */
internal data class SyncRequest(
    val since: Long,
    val page: String? = null,
    /** The history [since] belongs to, as the account last named it; null until it has (or after a reset). */
    val epoch: String? = null,
    val projects: List<ProjectWrite> = emptyList(),
    val deleted: List<ProjectRemoval> = emptyList(),
    val spaces: List<LocalSpace> = emptyList(),
    val deletedSpaces: List<LocalDeletion> = emptyList(),
)

/** A project as the account has it. */
internal data class RemoteProject(val id: String, val spaceId: String, val name: String, val updatedAt: String, val revision: Long)

/** A project the account has as deleted. */
internal data class ProjectDeletion(val id: String, val deletedAt: String, val revision: Long)

/**
 * What became of one write: [code] as the account names it, and the record as it is there after. [reason], with
 * `invalid`: the field the account refused (`name`, `updated_at`, `base_revision`).
 */
internal data class SyncOutcome(val id: String, val code: String, val project: RemoteProject? = null, val deleted: ProjectDeletion? = null,
    val reason: String? = null)

/**
 * What a sync brings back: the account's head ([revision]), the changes after [SyncRequest.since] up to [nextSince]
 * ([more] of them wait), an outcome for every write sent, and the account's spaces as they are. With [more], [page]
 * (protocol 2) is where the round goes on; null when the account doesn't give one.
 */
internal data class SyncDelta(
    val revision: Long,
    val nextSince: Long,
    val more: Boolean,
    val projects: List<RemoteProject>,
    val deleted: List<ProjectDeletion>,
    val outcomes: List<SyncOutcome>,
    val spaces: RemoteSpaces,
    val page: String? = null,
    /** The history the revisions belong to (protocol 1 since 14 November), kept with the cursor; null when not given. */
    val epoch: String? = null,
)
