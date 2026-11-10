package com.gabriele.pallino.data.tasks

import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.ProjectId
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.TaskId
import com.gabriele.pallino.data.tasks.Proposed
import kotlinx.coroutines.flow.Flow
import java.time.LocalDateTime

/** The tasks of every space. Grows with the screens that move to it. */
interface TaskRepository {
    /** Every task, in list order (subtasks and completed ones included); emits again after every change. */
    fun observeTasks(): Flow<List<Task>>

    /** Every task as it is now, once: for an operation, not for a screen. */
    suspend fun getTasks(): List<Task>

    /** The task [id] as it is now, or null. */
    suspend fun getTask(id: TaskId): Task?

    /**
     * Creates the tasks "Extract tasks" proposed that were [picked] (their indices), in [projectId]: one under another
     * becomes its subtask when that one is created too. Returns the tasks actually created (duplicates excluded).
     * When [source] is supplied, verifies that the note still matches it in the same transaction; a stale source
     * or invalid hierarchy creates nothing and returns an empty list.
     */
    suspend fun addProposed(proposed: List<Proposed>, picked: List<Int>, projectId: ProjectId?, source: Note? = null): List<Task>

    /** Adds a task with a new id (its person known by name in its space, tags capped); returns it as saved. */
    suspend fun add(task: Task): Task

    /**
     * Saves a change to a task; its subtasks in its project follow it to a new one. Moved to a later day or time, one
     * started by hand is to do again, unless the same change starts it.
     */
    suspend fun update(task: Task)

    /** Ticks a task (a habit moves to its next date instead), or unticks it. */
    suspend fun toggle(id: TaskId)

    /** Completes a task (a habit moves to its next date instead); nothing for one done already. */
    suspend fun complete(id: TaskId)

    /** Ticks a task and everything below it. */
    suspend fun completeTree(id: TaskId)

    /** Puts tasks back as they were before a completion (dates, habit statistics, subtasks), in one write. */
    suspend fun restore(before: List<Task>)

    /**
     * Starts a task by hand ([Task.started]), or with false puts it back to do; nothing for one that is done. One with
     * a day and a time that have come stays in progress all the same.
     */
    suspend fun setStarted(id: TaskId, started: Boolean)

    /**
     * Moves a task to tomorrow: the day after its own, or after today when it was overdue or had no date. One started
     * by hand is to do again.
     */
    suspend fun moveToTomorrow(id: TaskId)

    /** Adds a reminder at [at]. */
    suspend fun remindAgain(id: TaskId, at: LocalDateTime)

    /** Forgets the one-off reminders that have gone off by [now] (they have been shown). */
    suspend fun dropPastReminders(now: LocalDateTime)

    /** Puts [child] under [parent], or makes it top-level with null; false when that would break the two levels. */
    suspend fun setParent(child: TaskId, parent: TaskId?): Boolean

    /** Attaches a task to a note, or detaches it with null. */
    suspend fun attachToNote(task: TaskId, note: NoteId?)

    /** Moves one task to the trash (its subtasks stay); returns the trash entry. */
    suspend fun delete(id: TaskId): Long?

    /** Moves a task and all its subtasks to the trash. */
    suspend fun deleteTree(id: TaskId): Long?

    /** Moves a task to the trash, its subtasks up one level. */
    suspend fun deleteKeepingSubtasks(id: TaskId): Long?
}
