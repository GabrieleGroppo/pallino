package com.gabriele.pallino.data.projects.store

import androidx.compose.runtime.snapshotFlow
import com.gabriele.pallino.data.AppStore
import com.gabriele.pallino.data.Project
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.projects.ProjectRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/** [ProjectRepository] on the [AppStore]. */
class StoreProjectRepository(
    private val store: AppStore,
    private val main: CoroutineDispatcher = Dispatchers.Main.immediate,
) : ProjectRepository {
    override fun observeProjects(): Flow<List<Project>> = snapshotFlow { store.projects.toList() }
    override suspend fun resolve(space: SpaceId, token: String) = withContext(main) { store.resolveProject(space, token) }
}
