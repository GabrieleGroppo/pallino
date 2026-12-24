package me.pallino.logic.pool

import java.time.DateTimeException
import java.time.LocalDate

/** A stretch of a text written another way: [range] of it, and what stands there instead ([short]), before the spaces. */
data class Reworded(val range: IntRange, val short: String)

/**
 * The ways people write a day or an hour that the shared reading doesn't know ("5 gennaio", "January 5th", "il 3 marzo 2027",
 * "at 18"), written as it does ("5/1", "3/3/2027", "18:00"). The reading is shared with the web, so it stays as it is.
 * What is written instead is never longer, and spaces fill the rest: every letter after it keeps its place.
 */
fun plainWords(text: String): Pair<String, List<Reworded>> {
    val found = buildList {
        DAY_MONTH.findAll(text).forEach { m -> date(m, m.groupValues[1], m.groupValues[2], m.groupValues[3])?.let(::add) }
        MONTH_DAY.findAll(text).forEach { m -> date(m, m.groupValues[2], m.groupValues[1], m.groupValues[3])?.let(::add) }
        AT_HOUR.findAll(text).forEach { m ->
            val hour = m.groupValues[1].toInt()
            // from 1 to 6, the afternoon, as "alle 5": nobody plans a task at five in the morning
            if (hour in 1..6) add(Reworded(m.range, "${hour}pm")) else if (hour in 7..23) add(Reworded(m.range, "$hour:00"))
        }
    }.sortedBy { it.range.first }
    var out = text
    val kept = mutableListOf<Reworded>()
    found.forEach { r ->
        val room = r.range.count()
        if (r.short.length > room || kept.any { it.range.last >= r.range.first }) return@forEach
        kept += r
        out = out.replaceRange(r.range, r.short.padEnd(room))
    }
    return out to kept
}

private fun date(m: MatchResult, day: String, month: String, year: String): Reworded? {
    val at = MONTHS.indexOfFirst { month.lowercase() in it } + 1
    // a day that exists: 2024 is a leap year, as with no year 29 February is fine
    val exists = try { LocalDate.of(year.toIntOrNull() ?: 2024, at, day.toInt()); true } catch (_: DateTimeException) { false }
    return if (exists) Reworded(m.range, "${day.toInt()}/$at" + if (year.isEmpty()) "" else "/$year") else null
}

/** January to December: in English, in Italian and their short forms, but "set" ("3 set" is three sets). */
private val MONTHS = listOf(
    listOf("january", "gennaio", "jan", "gen"), listOf("february", "febbraio", "feb"), listOf("march", "marzo", "mar"),
    listOf("april", "aprile", "apr"), listOf("may", "maggio", "mag"), listOf("june", "giugno", "jun", "giu"),
    listOf("july", "luglio", "jul", "lug"), listOf("august", "agosto", "aug", "ago"), listOf("september", "settembre", "sept", "sep"),
    listOf("october", "ottobre", "oct", "ott"), listOf("november", "novembre", "nov"), listOf("december", "dicembre", "dec", "dic"),
)

private const val START = "(?<![\\p{L}\\p{N}/:.#&@~])"
private const val END = "(?![\\p{L}\\p{N}])"
private val NAMES = MONTHS.flatten().sortedByDescending { it.length }.joinToString("|")
private val ENGLISH = MONTHS.map { it.first() }.joinToString("|")
private val DAY_MONTH = Regex("$START(?:(?:on|il)\\s+|l['’])?(?:the\\s+)?(\\d{1,2})(?:st|nd|rd|th|°)?\\s+(?:of\\s+|di\\s+)?($NAMES)(?:\\s+(\\d{4}))?$END", RegexOption.IGNORE_CASE)
private val MONTH_DAY = Regex("$START(?:on\\s+)?($ENGLISH)\\s+(?:the\\s+)?(\\d{1,2})(?:st|nd|rd|th)?(?:,?\\s+(\\d{4}))?$END(?!:\\d)", RegexOption.IGNORE_CASE)

/** "at 18" at the end, or before what can follow an hour: "look at 3 houses" has none. */
private val AT_HOUR = Regex(
    "(?<![\\p{L}\\p{N}])at\\s(\\d{1,2})(?=\\s*(?:$|[,;.!#&@~]|(?:with|for|on|in|at|and|today|tonight|tomorrow|mon|tue|wed|thu|fri|sat|sun)(?:[a-z]*)$END))",
    RegexOption.IGNORE_CASE,
)
