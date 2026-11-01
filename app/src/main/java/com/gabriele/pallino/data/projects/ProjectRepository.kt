package com.gabriele.pallino.data.projects

import com.gabriele.pallino.data.Project
import com.gabriele.pallino.data.ProjectId
import com.gabriele.pallino.data.SpaceId
import kotlinx.coroutines.flow.Flow

/** The projects of every space. */
interface ProjectRepository {
    /** Every project, in list order; emits again after every change. */
    fun observeProjects(): Flow<List<Project>>

    /** The project of [space] that "&[token]" names, made if the space doesn't have it yet. */
    suspend fun resolve(space: SpaceId, token: String): Project

    /** Adds a project; names are unique in a space, so one it has by that name is returned instead. */
    suspend fun add(space: SpaceId, name: String): Project

    /** A new name; false (the old one stays) when it is empty or another project of the space has it. */
    suspend fun rename(id: ProjectId, name: String): Boolean

    /** Into the trash; its tasks and notes stay in the space, without a project. Returns the trash entry. */
    suspend fun delete(id: ProjectId): Long?
}
