package com.gabriele.pallino.data.local

import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.fitTask
import java.time.LocalDate

/**
 * Tasks read and written a row at a time, without [com.gabriele.pallino.data.DataEditor]: what the sync applies of a
 * page, at the cost of the page and not of every task, as [NoteRowsWriter] does for the notes. The rules are the
 * shared ones ([fitTask]); nothing is marked to send, the sync writes its own bookkeeping. Only inside a transaction
 * whose editor hasn't read the tasks (DataEditor.tasksLoaded).
 */
internal object TaskRowsWriter {
    /** The tasks [ids] here, whole. */
    fun read(dao: DataDao, ids: List<String>): Map<String, TaskRows> {
        val entities = ids.chunked(500).flatMap { dao.tasks(it) }
        val tags = ids.chunked(500).flatMap { dao.taskTags(it) }.groupBy { it.taskId }
        val reminders = ids.chunked(500).flatMap { dao.reminders(it) }.groupBy { it.taskId }
        return entities.associate { it.id to TaskRows(it, tags[it.id].orEmpty(), reminders[it.id].orEmpty()) }
    }

    /**
     * Writes [tasks] over those here ([before]), in their place, each changed at [updatedAt]'s instant; a new one goes at
     * the top, as one just made does.
     */
    fun write(dao: DataDao, tasks: Collection<Task>, before: Map<String, TaskRows>, today: LocalDate, updatedAt: (String) -> String?) {
        if (tasks.isEmpty()) return
        var top = dao.firstTaskPosition() ?: 0L
        val written = tasks.map { t ->
            val fitted = fitTask(t, { today }) { project -> dao.project(project.value)?.spaceId?.let(::SpaceId) }
            val position = before[t.id.value]?.task?.position ?: (top - ORDER_STEP).also { top = it }
            fitted.toRows(position).stamped(updatedAt(t.id.value))
        }
        val ids = written.map { it.task.id }
        dao.upsertTasks(written.map { it.task })
        ids.chunked(500).forEach {
            dao.deleteTaskTags(it)
            dao.deleteReminders(it)
        }
        dao.insertTaskTags(written.flatMap { it.tags })
        dao.insertReminders(written.flatMap { it.reminders })
    }

    fun model(rows: TaskRows): Task = rows.toModel()
}
