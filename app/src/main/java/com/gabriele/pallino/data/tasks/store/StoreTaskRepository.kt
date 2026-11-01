package com.gabriele.pallino.data.tasks.store

import androidx.compose.runtime.snapshotFlow
import com.gabriele.pallino.data.AppStore
import com.gabriele.pallino.data.ProjectId
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.tasks.TaskRepository
import com.gabriele.pallino.logic.Proposed
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/** [TaskRepository] on the [AppStore] the screens not yet moved still use: the same lists, the same rules. */
class StoreTaskRepository(
    private val store: AppStore,
    private val main: CoroutineDispatcher = Dispatchers.Main.immediate,
) : TaskRepository {
    override fun observeTasks(): Flow<List<Task>> = snapshotFlow { store.tasks.toList() }
    override suspend fun addProposed(proposed: List<Proposed>, picked: List<Int>, projectId: ProjectId?) =
        withContext(main) { store.addProposed(proposed, picked, projectId) }
}
