package com.gabriele.pallino.data.tasks.local

import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.DataEditor
import com.gabriele.pallino.data.local.RoomStore
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.ProjectId
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.TaskId
import com.gabriele.pallino.data.tasks.TaskRepository
import com.gabriele.pallino.data.tasks.Proposed
import kotlinx.coroutines.flow.Flow
import java.time.LocalDateTime

/** [TaskRepository] on the [RoomStore] the screens not yet moved still use: the same lists, the same rules. */
class RoomTaskRepository(private val data: RoomStore) : TaskRepository {
    override fun observeTasks(): Flow<List<Task>> = data.observe { tasks.toList() }
    override suspend fun getTasks(): List<Task> = data.get { tasks.toList() }
    override suspend fun getTask(id: TaskId): Task? = data.get { task(id) }
    override suspend fun addProposed(proposed: List<Proposed>, picked: List<Int>, projectId: ProjectId?, source: Note?) =
        data.edit { addProposed(proposed, picked, projectId, source) }
    override suspend fun add(task: Task) = data.edit { addTask(task) }
    override suspend fun update(task: Task) = data.edit { updateTask(task) }
    override suspend fun toggle(id: TaskId) = data.edit { toggleTask(id) }
    override suspend fun complete(id: TaskId) = data.edit { setDone(id) }
    override suspend fun completeTree(id: TaskId) = data.edit { completeTree(id) }
    override suspend fun restore(before: List<Task>) = data.edit { restoreTasks(before) }
    override suspend fun setStarted(id: TaskId, started: Boolean) = data.edit { setStarted(id, started) }
    override suspend fun moveToTomorrow(id: TaskId) = data.edit { moveToTomorrow(id) }
    override suspend fun remindAgain(id: TaskId, at: LocalDateTime) = data.edit { remindAgain(id, at) }
    override suspend fun dropPastReminders(now: LocalDateTime) = data.edit { dropPastReminders(now) }
    override suspend fun setParent(child: TaskId, parent: TaskId?) = data.edit { setParent(child, parent) }
    override suspend fun attachToNote(task: TaskId, note: NoteId?) = data.edit { attachTask(task, note) }
    override suspend fun delete(id: TaskId) = data.edit { deleteTask(id) }
    override suspend fun deleteTree(id: TaskId) = data.edit { deleteTree(id) }
    override suspend fun deleteKeepingSubtasks(id: TaskId) = data.edit { deleteKeepingSubtasks(id) }
}
