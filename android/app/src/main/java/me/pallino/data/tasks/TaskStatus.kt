package me.pallino.data.tasks

/**
 * Where a task is: to do, in progress, done. Not saved as such: done is [me.pallino.data.Task.done], and a
 * task is in progress when it was started by hand or its day and time have come
 * ([me.pallino.logic.tasks.statusAt]).
 */
enum class TaskStatus { Todo, InProgress, Done }
