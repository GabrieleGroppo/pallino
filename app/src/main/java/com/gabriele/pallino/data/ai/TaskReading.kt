package com.gabriele.pallino.data.ai

import java.time.LocalDate
import java.time.LocalTime

/**
 * One task as it is read from what was written: by the rules of Add, or by an AI engine that checks them. Only what a
 * sentence can say that the rules may read wrong, and where the task belongs: tags, people, durations, reminders and
 * repeats are written with their own marks (#, @, ~, ;, "ogni"), and the rules read those as they are.
 */
data class TaskReading(
    val title: String,
    val day: LocalDate? = null,
    val time: LocalTime? = null,
    val deadline: LocalDate? = null,
    val deadlineTime: LocalTime? = null,
    /** 1 urgent, 2 high, 3 medium; null for none. */
    val priority: Int? = null,
    val location: String? = null,
    /** The name of the space it goes in: the one Add is on, for the rules. */
    val space: String? = null,
    /** The name of its project in that space: written with "&" or picked on Add, for the rules; null for none. */
    val project: String? = null,
)
