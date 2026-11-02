package com.gabriele.pallino.data.projects.local

import com.gabriele.pallino.data.DataEditor
import com.gabriele.pallino.data.local.RoomStore
import com.gabriele.pallino.data.Project
import com.gabriele.pallino.data.ProjectId
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.projects.ProjectRepository
import kotlinx.coroutines.flow.Flow

/** [ProjectRepository] on the [RoomStore]. */
class RoomProjectRepository(private val data: RoomStore) : ProjectRepository {
    override fun observeProjects(): Flow<List<Project>> = data.observe { projects.toList() }
    override suspend fun resolve(space: SpaceId, token: String) = data.edit { resolveProject(space, token) }
    override suspend fun add(space: SpaceId, name: String) = data.edit { addProject(space, name) }
    override suspend fun rename(id: ProjectId, name: String) = data.edit { renameProject(id, name) }
    override suspend fun delete(id: ProjectId) = data.edit { deleteProject(id) }
}
