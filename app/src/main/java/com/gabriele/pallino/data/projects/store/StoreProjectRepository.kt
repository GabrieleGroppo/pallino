package com.gabriele.pallino.data.projects.store

import androidx.compose.runtime.snapshotFlow
import com.gabriele.pallino.data.AppStore
import com.gabriele.pallino.data.Project
import com.gabriele.pallino.data.projects.ProjectRepository
import kotlinx.coroutines.flow.Flow

/** [ProjectRepository] on the [AppStore]. */
class StoreProjectRepository(private val store: AppStore) : ProjectRepository {
    override fun observeProjects(): Flow<List<Project>> = snapshotFlow { store.projects.toList() }
}
