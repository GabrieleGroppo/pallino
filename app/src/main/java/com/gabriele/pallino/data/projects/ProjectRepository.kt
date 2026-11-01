package com.gabriele.pallino.data.projects

import com.gabriele.pallino.data.Project
import com.gabriele.pallino.data.SpaceId
import kotlinx.coroutines.flow.Flow

/** The projects of every space. */
interface ProjectRepository {
    /** Every project, in list order; emits again after every change. */
    fun observeProjects(): Flow<List<Project>>

    /** The project of [space] that "&[token]" names, made if the space doesn't have it yet. */
    suspend fun resolve(space: SpaceId, token: String): Project
}
