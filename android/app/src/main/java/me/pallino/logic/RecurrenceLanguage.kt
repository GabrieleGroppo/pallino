package me.pallino.logic

import me.pallino.data.Recurrence
import me.pallino.logic.tasks.asRecurrence
import java.time.LocalDate

/** A recognised repeat phrase. Masked before dates are parsed, so `every Monday` is one token. */
data class ParsedRecurrence(val rule: Recurrence, val range: IntRange, val weekday: String? = null) {
    fun first(today: LocalDate): LocalDate = weekday?.let { today.plusDays(dayOffset(it, today).toLong()) } ?: rule.first(today)
}

fun parseRecurrence(text: String): ParsedRecurrence? =
    me.pallino.logic.add.parseRecurrence(text)?.let { ParsedRecurrence(it.rule.asRecurrence(), it.range, it.weekday) }
