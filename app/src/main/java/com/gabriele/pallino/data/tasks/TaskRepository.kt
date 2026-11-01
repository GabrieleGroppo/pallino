package com.gabriele.pallino.data.tasks

import com.gabriele.pallino.data.Task
import kotlinx.coroutines.flow.Flow

/** The tasks of every space. Grows with the screens that move to it. */
interface TaskRepository {
    /** Every task, in list order (subtasks and completed ones included); emits again after every change. */
    fun observeTasks(): Flow<List<Task>>
}
