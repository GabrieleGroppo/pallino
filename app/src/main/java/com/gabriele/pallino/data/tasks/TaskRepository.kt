package com.gabriele.pallino.data.tasks

import com.gabriele.pallino.data.ProjectId
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.logic.Proposed
import kotlinx.coroutines.flow.Flow

/** The tasks of every space. Grows with the screens that move to it. */
interface TaskRepository {
    /** Every task, in list order (subtasks and completed ones included); emits again after every change. */
    fun observeTasks(): Flow<List<Task>>

    /**
     * Creates the tasks "Extract tasks" proposed that were [picked] (their indices), in [projectId]: one under another
     * becomes its subtask when that one is created too. Returns them.
     */
    suspend fun addProposed(proposed: List<Proposed>, picked: List<Int>, projectId: ProjectId?): List<Task>
}
