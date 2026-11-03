package com.gabriele.pallino.data.spaces

import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.sameSpaceName
import java.time.Instant

/*
 * The rules that bring the spaces here and on the Pallino Cloud account in step. The account decides each space by
 * its latest change (POST /v1/spaces/sync); here the phone chooses ids for what the account doesn't know yet, and
 * takes the account's answer.
 */

/**
 * An id on the account for every space here that has none: the account's space with the same name that no space here
 * has yet (two phones that both started with "Personal" share it, as an import joins spaces by name), else a new one.
 */
internal fun remoteIdsFor(local: LocalSpaces, remote: List<RemoteSpace>, newId: () -> String): Map<SpaceId, String> {
    val known = (local.spaces.mapNotNull { it.remoteId } + local.deleted.map { it.remoteId }).toSet()
    val free = remote.filter { it.id !in known }.toMutableList()
    return local.spaces.filter { it.remoteId == null }.associate { s ->
        val same = free.firstOrNull { sameSpaceName(it.name, s.name) }?.also { free.remove(it) }
        s.id to (same?.id ?: newId())
    }
}

/** One thing to do here after a sync. */
internal sealed interface SpaceSyncStep {
    /** Space [id] takes the account's [remote] (made when there is none), and is in step. */
    data class Take(val id: SpaceId, val remote: RemoteSpace) : SpaceSyncStep

    /** Space [id] is as the account has it, since [updatedAt]: nothing to send. */
    data class Settle(val id: SpaceId, val updatedAt: Instant) : SpaceSyncStep

    /** Space [id] was deleted on the account at [deletedAt], after its last change here: into the trash. */
    data class Remove(val id: SpaceId, val remoteId: String, val deletedAt: Instant) : SpaceSyncStep

    /** The account knows that [id] was deleted here. */
    data class Acknowledge(val id: SpaceId) : SpaceSyncStep

    /** [id]'s id on the account can't be used (another account's, or its deletion is past): it needs a new one. */
    data class Forget(val id: SpaceId) : SpaceSyncStep
}

/**
 * What the account's state [remote], the answer to [sent], does to the spaces here as they are [now]. The account has
 * already kept the latest change of each space it got, so its answer wins for those; what changed here while the
 * answer travelled stays to send, unless the account's change is later still. Forget steps come first, so that an id
 * on the account is free before another space here takes it.
 */
internal fun mergePlan(now: LocalSpaces, sent: LocalSpaces, remote: RemoteSpaces, isFree: (SpaceId) -> Boolean): List<SpaceSyncStep> {
    val sentSpaces = sent.spaces.associateBy { it.id }
    val sentDeletions = sent.deleted.filter { it.pending }.associateBy { it.id }
    val byRemote = now.spaces.filter { it.remoteId != null }.associateBy { it.remoteId!! }
    val deletedByRemote = now.deleted.associateBy { it.remoteId }
    fun unchanged(s: LocalSpace) = sentSpaces[s.id]?.let { it.updatedAt == s.updatedAt && it.remoteId == s.remoteId } == true
    val taken = mutableSetOf<SpaceId>()
    fun freeId(ids: List<SpaceId>) = (ids.firstOrNull { it !in taken && isFree(it) } ?: SpaceId.new()).also { taken += it }

    val forget = mutableListOf<SpaceSyncStep>()
    val steps = mutableListOf<SpaceSyncStep>()
    remote.rejected.forEach { id ->
        byRemote[id]?.let { forget += SpaceSyncStep.Forget(it.id) }
        deletedByRemote[id]?.let { forget += SpaceSyncStep.Forget(it.id) }
    }
    remote.spaces.filter { it.id !in remote.rejected }.forEach { r ->
        val here = byRemote[r.id]
        val deleted = deletedByRemote[r.id]
        when {
            here != null -> if (unchanged(here) || r.updatedAt.isAfter(here.updatedAt)) {
                steps += if (here.name == r.name && here.palette == r.palette && here.prompt == r.prompt) {
                    SpaceSyncStep.Settle(here.id, r.updatedAt)
                } else {
                    SpaceSyncStep.Take(here.id, r)
                }
            }
            // deleted here while the answer travelled: the deletion goes next time
            deleted != null && deleted.pending && sentDeletions[deleted.id]?.deletedAt != deleted.deletedAt -> Unit
            else -> {
                // new on the account, or changed there after it was deleted here: it comes (back)
                val id = freeId(listOfNotNull(deleted?.id, SpaceId(r.id)))
                if (deleted != null && id != deleted.id) forget += SpaceSyncStep.Forget(deleted.id)
                steps += SpaceSyncStep.Take(id, r)
            }
        }
    }
    val acknowledged = mutableSetOf<SpaceId>()
    remote.deleted.filter { it.id !in remote.rejected }.forEach { d ->
        val here = byRemote[d.id]
        val deleted = deletedByRemote[d.id]
        if (here != null && (unchanged(here) || !here.updatedAt.isAfter(d.deletedAt))) {
            steps += SpaceSyncStep.Remove(here.id, d.id, d.deletedAt)
        } else if (deleted != null && deleted.pending) {
            acknowledged += deleted.id
        }
    }
    // a deletion the account had nothing for (it never got the space): nothing more to say
    val onAccount = remote.spaces.map { it.id }.toSet() + remote.rejected
    now.deleted.filter { d -> d.pending && sentDeletions[d.id]?.deletedAt == d.deletedAt && d.remoteId !in onAccount }
        .forEach { acknowledged += it.id }
    return forget + steps + acknowledged.map(SpaceSyncStep::Acknowledge)
}
