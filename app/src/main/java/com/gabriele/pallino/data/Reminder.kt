package com.gabriele.pallino.data

import java.time.LocalDateTime

/** When to be reminded of a task: at a set moment, or some minutes before the task's own time. */
sealed interface Reminder {
    /** At a moment ("tomorrow 9:00"), whatever the task's date. */
    data class At(val time: LocalDateTime) : Reminder

    /** [minutes] before the task (its day at its time, in the morning without one): it moves with the task. */
    data class Before(val minutes: Int) : Reminder
}

/** How a reminder is saved, in the database and in backups: "at 2026-10-27T09:00", "before 30". */
fun Reminder.encode(): String = when (this) {
    is Reminder.At -> "at $time"
    is Reminder.Before -> "before $minutes"
}

fun decodeReminder(s: String): Reminder? {
    val (kind, value) = s.trim().split(' ', limit = 2).takeIf { it.size == 2 } ?: return null
    return when (kind) {
        "at" -> runCatching { Reminder.At(LocalDateTime.parse(value)) }.getOrNull()
        "before" -> value.toIntOrNull()?.takeIf { it >= 0 }?.let { Reminder.Before(it) }
        else -> null
    }
}

fun encodeReminders(list: List<Reminder>): String = list.joinToString(",") { it.encode() }

fun decodeReminders(s: String): List<Reminder> = s.split(',').mapNotNull(::decodeReminder)
