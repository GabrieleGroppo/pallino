package com.gabriele.pallino.data.tasks

import com.gabriele.pallino.data.Task

/**
 * A reviewable task. [parent] indexes an earlier top-level proposal; [under] is instead a top-level task that already
 * exists (the note's task it was proposed under, created by an earlier extraction). At most one of the two is set.
 * With [replaces] it is a change to that task of the note, whose words changed: [task] is it (same id) with what the
 * note now says, and it has neither parent nor under. Evidence is never persisted as note content.
 */
data class Proposed(
    val task: Task,
    val parent: Int? = null,
    val evidence: String? = null,
    val under: Task? = null,
    val replaces: Task? = null,
) {
    /** Under another task, proposed or existing. */
    val isSubtask get() = parent != null || under != null
}
