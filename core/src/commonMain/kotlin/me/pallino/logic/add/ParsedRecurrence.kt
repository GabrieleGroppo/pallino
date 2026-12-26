// Adapted from Pallino Android (a591c29), AGPL-3.0-or-later. See LICENSE.
package me.pallino.logic.add

import me.pallino.logic.recurrence.Recurrence
import me.pallino.logic.recurrence.RepeatUnit

/** A recognised repeat phrase. Masked before dates are parsed, so `every Monday` is one token. */
data class ParsedRecurrence(val rule: Recurrence, val range: IntRange, val weekday: String? = null) {
    fun first(today: Int, calendar: AddCalendar): Int =
        weekday?.let { today + calendar.dayOffset(it, today) } ?: rule.first(today)
}

private const val weekday = "mon(?:day)?|tue(?:s(?:day)?)?|wed(?:nesday)?|thu(?:r(?:s(?:day)?)?)?|fri(?:day)?|sat(?:urday)?|sun(?:day)?|luned[iì]|marted[iì]|mercoled[iì]|gioved[iì]|venerd[iì]|sabato|domenica"
private const val periods = "weekdays?|working days?|giorn[oi] lavorativ[oi]|giorn[oi] ferial[ei]|days?|weeks?|months?|years?|giorn[oi]|settiman[ae]|mes[ei]|ann[oi]"
private val re = Regex("${TaskParse.WB}(?:(every|ogni)(!)?\\s+(?:([1-9]\\d{0,2})\\s+)?($periods|$weekday)|daily|weekly|monthly|yearly|quotidianamente|tutti i giorni)${TaskParse.WE}", RegexOption.IGNORE_CASE)
private val weekdayRegex = Regex(weekday, RegexOption.IGNORE_CASE)

fun parseRecurrence(text: String): ParsedRecurrence? {
    val m = re.find(text) ?: return null
    val token = m.groupValues[4].lowercase().ifEmpty { m.value.lowercase() }
    val interval = m.groupValues[3].toIntOrNull() ?: 1
    val isWeekday = weekdayRegex.matches(token)
    val unit = when {
        isWeekday || token.startsWith("week") && token != "weekdays" && token != "weekday" || token.startsWith("settiman") -> RepeatUnit.Week
        token.startsWith("month") || token.startsWith("mes") -> RepeatUnit.Month
        token.startsWith("year") || token.startsWith("ann") -> RepeatUnit.Year
        token in setOf("weekday", "weekdays", "working day", "working days") || token.contains("lavorativ") || token.contains("ferial") -> RepeatUnit.Weekday
        else -> RepeatUnit.Day
    }
    if (unit == RepeatUnit.Weekday && interval != 1 || isWeekday && (interval != 1 || m.groupValues[2].isNotEmpty())) return null
    return ParsedRecurrence(Recurrence(unit, interval, m.groupValues[2].isNotEmpty()), m.range, token.takeIf { isWeekday })
}
