package com.gabriele.pallino.logic.keys

import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.keys.KeyAction
import com.gabriele.pallino.data.keys.KeyKind

/*
 * What a key may do, as the server takes it (API.md, «Chiavi API»): any action but read and create needs read on the
 * same kind, as whoever changes or deletes a record sees it.
 */

/**
 * [actions] of one kind with [action] turned on or off. Turning on one that needs read turns read on too; turning read
 * off leaves only create.
 */
fun toggled(actions: Set<KeyAction>, action: KeyAction): Set<KeyAction> = when {
    action in actions && action == KeyAction.Read -> actions.filterTo(mutableSetOf()) { it == KeyAction.Create }
    action in actions -> actions - action
    action == KeyAction.Read || action == KeyAction.Create -> actions + action
    else -> actions + action + KeyAction.Read
}

/** What a key may do, space by space, with [action] of [kind] in [space] turned on or off; what is left empty goes. */
fun Map<SpaceId, Map<KeyKind, Set<KeyAction>>>.toggled(space: SpaceId, kind: KeyKind, action: KeyAction): Map<SpaceId, Map<KeyKind, Set<KeyAction>>> {
    val kinds = this[space].orEmpty()
    val now = (kinds + (kind to toggled(kinds[kind].orEmpty(), action))).filterValues { it.isNotEmpty() }
    return if (now.isEmpty()) this - space else this + (space to now)
}
