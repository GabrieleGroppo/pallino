package com.gabriele.pallino.data.tasks

import com.gabriele.pallino.data.Task

/** A reviewable task; parent indexes an earlier top-level proposal. Evidence is never persisted as note content. */
data class Proposed(val task: Task, val parent: Int? = null, val evidence: String? = null)
