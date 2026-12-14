package com.gabriele.pallino.data.projects

import com.gabriele.pallino.data.Project
import com.gabriele.pallino.data.ProjectId
import com.gabriele.pallino.data.SpaceId
import kotlinx.coroutines.flow.Flow

/**
 * The most projects the user can make in a space, for now: a long list has no use on a phone, and a space that goes away
 * elsewhere leaves one trash entry per project. An import, a restore, the trash or the account can bring more: nothing
 * is lost, and a new one can be made again under the limit.
 */
const val MAX_PROJECTS = 10

/** The projects of every space. */
interface ProjectRepository {
    /** Every project, in list order; emits again after every change. */
    fun observeProjects(): Flow<List<Project>>

    /** Every project as it is now, once. */
    suspend fun getProjects(): List<Project>

    /** The project of [space] that "&[token]" names, made if the space doesn't have it yet and has room for it. */
    suspend fun resolve(space: SpaceId, token: String): AddProjectResult

    /** Adds a project, unless there are already [MAX_PROJECTS]; names are unique in a space, so one it has by that name is returned instead. */
    suspend fun add(space: SpaceId, name: String): AddProjectResult

    /** A new name; false (the old one stays) when it is empty or another project of the space has it. */
    suspend fun rename(id: ProjectId, name: String): Boolean

    /** The project's icon, by its key; empty for none. */
    suspend fun setIcon(id: ProjectId, icon: String): Boolean

    /** Into the trash; its tasks and notes stay in the space, without a project. Returns the trash entry. */
    suspend fun delete(id: ProjectId): Long?
}
