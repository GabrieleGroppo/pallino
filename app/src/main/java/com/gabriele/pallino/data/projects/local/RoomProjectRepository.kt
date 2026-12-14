package com.gabriele.pallino.data.projects.local

import com.gabriele.pallino.data.DataEditor
import com.gabriele.pallino.data.local.RoomStore
import com.gabriele.pallino.data.Project
import com.gabriele.pallino.data.ProjectId
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.projects.AddProjectResult
import com.gabriele.pallino.data.projects.ProjectRepository
import kotlinx.coroutines.flow.Flow

/** [ProjectRepository] on the [RoomStore]. */
class RoomProjectRepository(private val data: RoomStore) : ProjectRepository {
    override fun observeProjects(): Flow<List<Project>> = data.observe { projects.toList() }
    override suspend fun getProjects(): List<Project> = data.get { projects.toList() }
    // counted in the same transaction as the add, so two at once can't go over the limit
    override suspend fun resolve(space: SpaceId, token: String) = data.edit { result(resolveProject(space, token)) }
    override suspend fun add(space: SpaceId, name: String) = data.edit { result(makeProject(space, name)) }
    override suspend fun rename(id: ProjectId, name: String) = data.edit { renameProject(id, name) }
    override suspend fun setIcon(id: ProjectId, icon: String) = data.edit { setProjectIcon(id, icon) }
    override suspend fun delete(id: ProjectId) = data.edit { deleteProject(id) }

    private fun result(project: Project?) = project?.let(AddProjectResult::Added) ?: AddProjectResult.Full
}
