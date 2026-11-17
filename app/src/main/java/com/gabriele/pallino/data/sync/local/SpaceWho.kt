package com.gabriele.pallino.data.sync.local

import com.gabriele.pallino.data.ME
import com.gabriele.pallino.data.local.SpaceMembersCodec
import com.gabriele.pallino.data.local.SpaceSyncEntity
import com.gabriele.pallino.data.personKey

/**
 * Who a task is for in one space, as the account has it and as this phone does (pallino-cloud's DATA.md, «who»). On the
 * account `who` is empty, the membership of a member of the space, or the name of a person without an account; "me"
 * never travels. Here it is "me", a person's name, or empty. [membership] is this account's in the space, [members]
 * everyone in it as last known, those who left too.
 */
internal class SpaceWho(private val membership: String?, private val members: List<SpaceMembersCodec.Row>) {
    /**
     * [wire] as this phone has it: "me" for this account's membership, a member's name (the last known, for one who
     * left), a name as written; empty for nobody, and for a membership never heard of here (the account keeps it, see
     * TaskSyncEntity.who).
     */
    fun here(wire: String): String = when {
        wire.isEmpty() -> ""
        membership != null && wire.equals(membership, ignoreCase = true) -> ME
        MEMBERSHIP.matches(wire.lowercase()) -> members.firstOrNull { it.id.equals(wire, ignoreCase = true) }?.name.orEmpty()
        else -> wire
    }

    /**
     * [local] as it travels: this account's membership for "me", a member's for their name (one still there first), the
     * name as written for a person without an account; null for "me" while this account's membership here isn't known.
     */
    fun wire(local: String): String? = when {
        local.isEmpty() -> ""
        local == ME -> membership
        personKey(local).isEmpty() -> local
        else -> members.sortedBy { it.role == SpaceMembersCodec.LEFT }.firstOrNull { personKey(it.name) == personKey(local) }?.id ?: local
    }

    companion object {
        private val MEMBERSHIP = Regex("^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$")

        fun of(row: SpaceSyncEntity?) = SpaceWho(row?.membershipId, row?.members?.let(SpaceMembersCodec::read).orEmpty())
    }
}
