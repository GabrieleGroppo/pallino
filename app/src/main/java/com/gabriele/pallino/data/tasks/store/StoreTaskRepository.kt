package com.gabriele.pallino.data.tasks.store

import androidx.compose.runtime.snapshotFlow
import com.gabriele.pallino.data.AppStore
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.ProjectId
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.TaskId
import com.gabriele.pallino.data.tasks.TaskRepository
import com.gabriele.pallino.logic.Proposed
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.time.LocalDateTime

/** [TaskRepository] on the [AppStore] the screens not yet moved still use: the same lists, the same rules. */
class StoreTaskRepository(
    private val store: AppStore,
    private val main: CoroutineDispatcher = Dispatchers.Main.immediate,
) : TaskRepository {
    override fun observeTasks(): Flow<List<Task>> = snapshotFlow { store.tasks.toList() }
    override suspend fun addProposed(proposed: List<Proposed>, picked: List<Int>, projectId: ProjectId?) =
        withContext(main) { store.addProposed(proposed, picked, projectId) }
    override suspend fun add(task: Task) = withContext(main) { store.addTask(task) }
    override suspend fun update(task: Task) = withContext(main) { store.updateTask(task) }
    override suspend fun toggle(id: TaskId) = withContext(main) { store.toggleTask(id) }
    override suspend fun complete(id: TaskId) = withContext(main) { store.setDone(id) }
    override suspend fun completeTree(id: TaskId) = withContext(main) { store.completeTree(id) }
    override suspend fun restore(before: List<Task>) = withContext(main) { store.restoreTasks(before) }
    override suspend fun moveToTomorrow(id: TaskId) = withContext(main) { store.moveToTomorrow(id) }
    override suspend fun remindAgain(id: TaskId, at: LocalDateTime) = withContext(main) { store.remindAgain(id, at) }
    override suspend fun dropPastReminders(now: LocalDateTime) = withContext(main) { store.dropPastReminders(now) }
    override suspend fun setParent(child: TaskId, parent: TaskId?) = withContext(main) { store.setParent(child, parent) }
    override suspend fun attachToNote(task: TaskId, note: NoteId?) = withContext(main) { store.attachTask(task, note) }
    override suspend fun delete(id: TaskId) = withContext(main) { store.deleteTask(id) }
    override suspend fun deleteTree(id: TaskId) = withContext(main) { store.deleteTree(id) }
    override suspend fun deleteKeepingSubtasks(id: TaskId) = withContext(main) { store.deleteKeepingSubtasks(id) }
}
