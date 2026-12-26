package me.pallino.data.projects

import me.pallino.data.Project

internal data class PendingProject(val local: Project?, val localId: String, val remoteId: String, val updatedAt: String,
    val deletedAt: String?, val baseRevision: Long)
