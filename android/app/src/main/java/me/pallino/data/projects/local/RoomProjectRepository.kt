package me.pallino.data.projects.local

import me.pallino.data.DataEditor
import me.pallino.data.local.RoomStore
import me.pallino.data.Project
import me.pallino.data.ProjectId
import me.pallino.data.SpaceId
import me.pallino.data.projects.AddProjectResult
import me.pallino.data.projects.ProjectRepository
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
