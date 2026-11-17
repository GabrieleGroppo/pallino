package com.gabriele.pallino.data.spaces

import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.freeSpaceName
import com.gabriele.pallino.data.sameSpaceName
import java.time.Instant

/*
 * The rules that bring the spaces here and on the Pallino Cloud account in step. The account decides each space by
 * its latest change (POST /v1/spaces/sync); here the phone chooses ids for what the account doesn't know yet, and
 * takes the account's answer. A space is its id, not its name: two spaces with the same name and different ids stay two.
 */

/** How long a name can be on the account (pallino-cloud's limit), and what a number after it can take. */
private const val MAX_NAME_ON_ACCOUNT = 100
private const val ROOM_FOR_A_NUMBER = 6

private val CANONICAL_UUID = Regex("^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$")

/**
 * An id on the account for every space here that has none. The account's space with the same id is the same space
 * (a backup restored, a phone erased): they merge, the latest change winning. So that this works later too, a space
 * goes to the account with its own id when it can; only one that isn't usable there gets a new one.
 *
 * A name alone joins nothing, with one exception: a space with nothing in it takes the account's with its name that no
 * space here has yet. There is nothing to mix, and every new phone would otherwise add an empty "Personal 2".
 */
internal fun remoteIdsFor(local: LocalSpaces, remote: List<RemoteSpace>, newId: () -> String): Map<SpaceId, String> {
    val known = (local.spaces.mapNotNull { it.remoteId } + local.deleted.map { it.remoteId }).toMutableSet()
    val onAccount = remote.map { it.id }.toSet()
    val unlinked = local.spaces.filter { it.remoteId == null }
    val ids = mutableMapOf<SpaceId, String>()
    // the same id first, so that an empty space can't take the one another space here is
    unlinked.filter { it.id.value in onAccount && it.id.value !in known }.forEach { s ->
        ids[s.id] = s.id.value
        known += s.id.value
    }
    unlinked.filter { it.id !in ids }.forEach { s ->
        val same = if (s.empty) remote.firstOrNull { it.id !in known && sameSpaceName(it.name, s.name) }?.id else null
        val own = s.id.value.takeIf { CANONICAL_UUID.matches(it) && it !in known && it !in onAccount }
        val id = same ?: own ?: newId()
        ids[s.id] = id
        known += id
    }
    return ids
}

/** The [name] a space takes when the account has others by its name, and the space [twinOf] that keeps it. */
internal data class TwinName(val name: String, val twinOf: String)

/**
 * What to do with the spaces of [spaces] that share a name: the one with the lowest id keeps it, the others get a number,
 * and the phone sends that to the account. It depends only on what the account answered, so that two phones looking at
 * the same answer choose the same and don't rename each other's spaces back and forth. A space another account shares
 * here keeps its name before any of this account's: only its owner can rename it, and the account would ignore the
 * number this phone sent (see [SpaceSyncStep.Take]).
 */
internal fun twinNames(spaces: List<RemoteSpace>): Map<String, TwinName> {
    val keepers = mutableListOf<RemoteSpace>()
    val twins = mutableListOf<Pair<RemoteSpace, RemoteSpace>>()
    spaces.sortedWith(compareBy<RemoteSpace> { it.owned }.thenBy { it.id }).forEach { s ->
        val keeper = keepers.firstOrNull { sameSpaceName(it.name, s.name) }
        if (keeper == null) keepers += s else twins += s to keeper
    }
    val taken = keepers.map { it.name }.toMutableList()
    return twins.associate { (s, keeper) ->
        val name = freeSpaceName(s.name.trim().withRoomForANumber(), taken)
        taken += name
        s.id to TwinName(name, keeper.id)
    }
}

/** The account refuses a name that is too long, and with it the whole sync. */
private fun String.withRoomForANumber(): String {
    val most = MAX_NAME_ON_ACCOUNT - ROOM_FOR_A_NUMBER
    return if (codePointCount(0, length) <= most) this else substring(0, offsetByCodePoints(0, most)).trimEnd()
}

/** One thing to do here after a sync. */
internal sealed interface SpaceSyncStep {
    /**
     * Space [id] takes the account's [remote] (made when there is none), and is in step; unless the account has another
     * space by its name, [twinOf] the one keeping it: then it is called [name] here, and that goes to the account, if
     * the space is this account's ([RemoteSpace.owned]). Another account's keeps the number here only.
     */
    data class Take(val id: SpaceId, val remote: RemoteSpace, val name: String = remote.name, val twinOf: String? = null) : SpaceSyncStep

    /** Space [id] is as the account has it, since [updatedAt]: nothing to send. */
    data class Settle(val id: SpaceId, val updatedAt: Instant) : SpaceSyncStep

    /**
     * Space [id] was deleted on the account at [deletedAt], after its last change here: into the trash. With
     * [lostAccess] it is still there for the others and this account is out of it: what in it is on the account goes
     * from here without the trash (see RoomSpaceSyncStore).
     */
    data class Remove(val id: SpaceId, val remoteId: String, val deletedAt: Instant, val lostAccess: Boolean = false) : SpaceSyncStep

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
    val twins = twinNames(remote.spaces.filter { it.id !in remote.rejected })
    fun take(id: SpaceId, r: RemoteSpace) = twins[r.id].let { SpaceSyncStep.Take(id, r, it?.name ?: r.name, it?.twinOf) }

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
            // at the same instant the account's stands: that also sets right a name that found its place taken last time
            here != null -> if (unchanged(here) || !r.updatedAt.isBefore(here.updatedAt)) {
                steps += if (r.id !in twins && here.name == r.name && here.palette == r.palette && here.prompt == r.prompt) {
                    SpaceSyncStep.Settle(here.id, r.updatedAt)
                } else {
                    take(here.id, r)
                }
            }
            // deleted here while the answer travelled: the deletion goes next time
            deleted != null && deleted.pending && sentDeletions[deleted.id]?.deletedAt != deleted.deletedAt -> Unit
            else -> {
                // new on the account, or changed there after it was deleted here: it comes (back)
                val id = freeId(listOfNotNull(deleted?.id, SpaceId(r.id)))
                if (deleted != null && id != deleted.id) forget += SpaceSyncStep.Forget(deleted.id)
                steps += take(id, r)
            }
        }
    }
    val acknowledged = mutableSetOf<SpaceId>()
    remote.deleted.filter { it.id !in remote.rejected }.forEach { d ->
        val here = byRemote[d.id]
        val deleted = deletedByRemote[d.id]
        // out of a space shared with this account: whatever changed here, it is no longer this account's
        if (here != null && (d.lostAccess || unchanged(here) || !here.updatedAt.isAfter(d.deletedAt))) {
            steps += SpaceSyncStep.Remove(here.id, d.id, d.deletedAt, d.lostAccess)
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
