package com.gabriele.pallino.logic.tasks

import com.gabriele.pallino.data.ME
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.Task

/**
 * Which tasks assigned to someone else Focus and Timeline leave out: they show what there is for you to do, and a
 * task of another person is theirs. Those of nobody stay. In a space you own (yours alone, or one you share) they
 * show with [showWhereOwner]; in one another account shares with you ([memberOf]), never.
 */
data class OthersTasks(val memberOf: Set<SpaceId> = emptySet(), val showWhereOwner: Boolean = false) {
    /** [t] is someone else's, and isn't shown here. */
    fun hides(t: Task): Boolean = t.who.isNotEmpty() && t.who != ME && (t.space in memberOf || !showWhereOwner)
}
