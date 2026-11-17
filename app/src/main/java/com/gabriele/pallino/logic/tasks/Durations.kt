package com.gabriele.pallino.logic.tasks

import com.gabriele.pallino.data.MAX_DURATION_MINUTES
import com.gabriele.pallino.logic.durationLabel
import java.time.Duration

// compiled once, not at every call
private val DURATION_AT_CURSOR = Regex("(?<!\\S)~([\\p{L}\\p{N}.,]*)$")


/*
 * How long a task takes, written after "~" ("about"): "~15m", "~30min", "~1h", "~1h30", "~1.5h", "~2 ore", "~45 min".
 * From a minute to a day: longer is not a block of a day, which is what a duration is for (planning).
 */

/**
 * A duration as written, without "~". Four groups: hours (a decimal one too); the minutes right after them ("1h30") or,
 * after a space, with their unit ("1h 30m", "1 ora 30 min"); minutes alone. A number needs its unit: "30" is not one.
 */
private const val DURATION_BODY =
    "(\\d{1,2}(?:[.,]\\d)?)\\s?(?:hours|hour|hrs|hr|h|ore|ora)" +
        "(?:(\\d{1,2})(?:min|m)?|\\s(\\d{1,2})\\s?(?:minutes|minute|minuti|min|m))?" +
        "|(\\d{1,4})\\s?(?:minutes|minute|minuti|mins|min|m)"

/** "~1h30" in a task: alone (a space or nothing around it), so "a~1h" is no duration. */
const val DURATION_RE = "(?<!\\S)~(?:$DURATION_BODY)(?![\\p{L}\\p{N}])"

private val durationRe = Regex(DURATION_RE, RegexOption.IGNORE_CASE)
private val bodyRe = Regex(DURATION_BODY, RegexOption.IGNORE_CASE)

/** The minutes of a match of [DURATION_RE] or of the body alone, or null when it isn't a duration a task can have. */
private fun minutesOf(m: MatchResult): Int? {
    val (hours, tight, spaced, alone) = m.destructured
    val minutes = when {
        alone.isNotEmpty() -> alone.toInt()
        else -> {
            val h = hours.replace(',', '.').toDouble()
            val extra = (tight.ifEmpty { spaced }).toIntOrNull() ?: 0
            // "1.5h30" makes no sense, and minutes after the hours are less than an hour
            if (extra >= 60 || (extra > 0 && h % 1.0 != 0.0)) return null
            Math.round(h * 60).toInt() + extra
        }
    }
    return minutes.takeIf { it in 1..MAX_DURATION_MINUTES }
}

/** The first duration written in [text] ("~1h30"), with where it is; null if there is none. */
fun findDuration(text: String): Pair<Duration, IntRange>? =
    durationRe.findAll(text).firstNotNullOfOrNull { m -> minutesOf(m)?.let { Duration.ofMinutes(it.toLong()) to m.range } }

/**
 * A duration typed on its own, without "~": "45m", "1h30", "2 ore". With [bareMinutes] a number alone is minutes
 * ("45"), as in a field that asks for them.
 */
fun parseDuration(text: String, bareMinutes: Boolean = false): Duration? {
    val t = text.trim()
    if (bareMinutes) t.toIntOrNull()?.let { n -> return n.takeIf { it in 1..MAX_DURATION_MINUTES }?.let { Duration.ofMinutes(it.toLong()) } }
    return bodyRe.matchEntire(t)?.let(::minutesOf)?.let { Duration.ofMinutes(it.toLong()) }
}

/** "15 min", "1 h 30 min", "1 day": the label of a task's duration. */
fun durationLabel(d: Duration): String = durationLabel(d.toMinutes().toInt())

/** How "~" writes it: "15m", "1h", "1h30". */
fun durationToken(d: Duration): String {
    val m = d.toMinutes().toInt()
    return when {
        m < 60 -> "${m}m"
        m % 60 == 0 -> "${m / 60}h"
        else -> "${m / 60}h${"%02d".format(m % 60)}"
    }
}

/** What follows a "~" being typed right before the cursor ("~1h" → "1h", "~" → ""), or null. */
fun durationTokenAtCursor(text: String, cursor: Int): String? =
    DURATION_AT_CURSOR.find(text.substring(0, cursor.coerceIn(0, text.length)))?.groupValues?.get(1)

/** The usual durations, offered after "~": the ones that start with what is typed. */
fun durationSuggestions(typed: String): List<Duration> =
    listOf(15, 30, 60, 120).map { Duration.ofMinutes(it.toLong()) }
        .filter { typed.isEmpty() || durationToken(it).startsWith(typed, ignoreCase = true) }
