package com.gabriele.pallino.data.tasks

import com.gabriele.pallino.data.Task

/**
 * A reviewable task. [parent] indexes an earlier top-level proposal; [under] is instead a top-level task that already
 * exists (the note's task it was proposed under, created by an earlier extraction). At most one of the two is set.
 * Evidence is never persisted as note content.
 */
data class Proposed(val task: Task, val parent: Int? = null, val evidence: String? = null, val under: Task? = null) {
    /** Under another task, proposed or existing. */
    val isSubtask get() = parent != null || under != null
}
