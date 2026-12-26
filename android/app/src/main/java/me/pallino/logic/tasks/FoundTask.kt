package me.pallino.logic.tasks

import me.pallino.data.SpaceId
import me.pallino.data.Task
import me.pallino.data.TaskId
import me.pallino.data.ai.AiTask
import me.pallino.data.capTags
import me.pallino.data.settings.DayParts
import me.pallino.logic.TaskParse
import me.pallino.logic.formatTime
import java.time.LocalDate
import java.time.LocalDateTime

/** What the AI found as a task, in no project yet. [saidDay] is the day it says, without the one a repeat or an hour alone give it. */
internal class FoundTask(val task: Task, val saidDay: LocalDate?)

private val DATE_MENTION = Regex("\\b(?:${TaskParse.DW})\\b", RegexOption.IGNORE_CASE)

/**
 * [AiTask] as a task of [space]. A single explicit date in the exact source quote can be checked deterministically: this
 * corrects a model confusing today and tomorrow without changing which actions it found.
 */
internal fun AiTask.found(space: SpaceId, now: LocalDateTime, dayParts: DayParts): FoundTask {
    val today = now.toLocalDate()
    val parsed = TaskParse(evidence, now = now, dayParts = dayParts)
    val grounded = if (DATE_MENTION.findAll(evidence).count() == 1) parsed.toTask(space) else null
    val saidDay = when {
        grounded != null && parsed.dateWord != null -> grounded.day
        grounded != null && parsed.deadlineWord != null -> null
        else -> day
    }
    val due = if (grounded != null && parsed.deadlineWord != null) grounded.deadline else deadline
    val hour = time?.let { formatTime(it.toString()) }
    return FoundTask(
        Task(
            TaskId.new(), space, title, desc = description.orEmpty(),
            // as when it's written: a repeat starts on its first day, a time alone means today
            day = saidDay ?: recurrence?.first(today) ?: hour?.let { today },
            time = hour.orEmpty(), deadline = due,
            deadlineTime = deadlineTime?.takeIf { due != null }?.let { formatTime(it.toString()) }.orEmpty(),
            prio = priority ?: 4, tags = capTags(tags), who = assignee.orEmpty(), location = location.orEmpty(),
            reminders = reminders, recurrence = recurrence, source = evidence,
        ),
        saidDay,
    )
}
