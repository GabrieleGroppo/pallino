package me.pallino.data.ai

import me.pallino.data.Recurrence
import me.pallino.data.Reminder
import java.time.LocalDate
import java.time.LocalTime

/**
 * A task an engine found, already checked against the note. Only [title] and [evidence] are always there; the rest
 * is what the note says, when it says it (engines with the shorter protocol give only the dates and the parent).
 */
data class AiTask(
    val title: String,
    val day: LocalDate? = null,
    val deadline: LocalDate? = null,
    val parent: Int? = null,
    val evidence: String,
    val description: String? = null,
    val time: LocalTime? = null,
    val deadlineTime: LocalTime? = null,
    /** 1 urgent, 2 high, 3 medium; null for none. */
    val priority: Int? = null,
    val tags: List<String> = emptyList(),
    val assignee: String? = null,
    val location: String? = null,
    val reminders: List<Reminder> = emptyList(),
    val recurrence: Recurrence? = null,
    /** Of what was dictated: the one of [TaskExtractionRequest.spaces] it is for, by its place there; null when nothing says. */
    val space: Int? = null,
    /** And its project: one there is, or a new one asked for by name. */
    val project: String? = null,
)
