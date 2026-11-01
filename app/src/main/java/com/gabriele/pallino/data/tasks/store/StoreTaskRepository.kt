package com.gabriele.pallino.data.tasks.store

import androidx.compose.runtime.snapshotFlow
import com.gabriele.pallino.data.AppStore
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.tasks.TaskRepository
import kotlinx.coroutines.flow.Flow

/** [TaskRepository] on the [AppStore] the screens not yet moved still use: the same lists, the same rules. */
class StoreTaskRepository(private val store: AppStore) : TaskRepository {
    override fun observeTasks(): Flow<List<Task>> = snapshotFlow { store.tasks.toList() }
}
