package com.gabriele.pallino.data.projects

import com.gabriele.pallino.data.Project
import java.time.Instant

internal data class PendingProject(val local: Project?, val localId: String, val remoteId: String, val updatedAt: String,
    val deletedAt: String?, val baseRevision: Long)

/** A later edit stays pending, regardless of the response's timestamp. */
internal fun samePending(a: PendingProject, b: PendingProject): Boolean =
    a.updatedAt == b.updatedAt && a.deletedAt == b.deletedAt && a.remoteId == b.remoteId && a.local == b.local
