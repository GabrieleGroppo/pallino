package com.gabriele.pallino.data.tasks

/**
 * Where a task is: to do, in progress, done. Not saved as such: done is [com.gabriele.pallino.data.Task.done], and a
 * task is in progress when it was started by hand or its day and time have come
 * ([com.gabriele.pallino.logic.tasks.statusAt]).
 */
enum class TaskStatus { Todo, InProgress, Done }
