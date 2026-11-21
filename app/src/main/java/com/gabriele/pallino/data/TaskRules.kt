package com.gabriele.pallino.data

import java.time.LocalDate

/**
 * [task] as the app keeps it: three tags at most, a recurring task on a day of its rule (the first from [today] when it
 * has none) and anchored to it, a project only of its own space ([projectSpace] says a project's, null for none).
 * [DataEditor] and the tasks the sync writes a row at a time share it.
 */
internal fun fitTask(task: Task, today: () -> LocalDate, projectSpace: (ProjectId) -> SpaceId?): Task =
    task.copy(tags = capTags(task.tags)).let { original ->
        val r = original.recurrence
        val date = r?.let { original.day ?: it.first(today()) }
        val t = if (r == null || date == null) original else original.copy(
            day = date,
            recurrence = r.copy(anchorDay = r.anchorDay ?: date.dayOfMonth),
        )
        if (t.projectId == null || projectSpace(t.projectId) == t.space) t else t.copy(projectId = null)
    }
