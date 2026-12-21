package me.pallino.logic.tasks

import me.pallino.logic.durationLabel
import java.time.Duration

// compiled once, not at every call
private val DURATION_AT_CURSOR = Regex("(?<!\\S)~([\\p{L}\\p{N}.,]*)$")

fun findDuration(text: String): Pair<Duration, IntRange>? =
    me.pallino.logic.add.findDuration(text)?.let { (minutes, range) -> Duration.ofMinutes(minutes.toLong()) to range }

fun parseDuration(text: String, bareMinutes: Boolean = false): Duration? =
    me.pallino.logic.add.parseDuration(text, bareMinutes)?.let { Duration.ofMinutes(it.toLong()) }

fun durationLabel(d: Duration): String = durationLabel(d.toMinutes().toInt())

fun durationToken(d: Duration): String = me.pallino.logic.add.durationToken(d.toMinutes().toInt())

/** What follows a "~" being typed right before the cursor ("~1h" → "1h", "~" → ""), or null. */
fun durationTokenAtCursor(text: String, cursor: Int): String? =
    DURATION_AT_CURSOR.find(text.substring(0, cursor.coerceIn(0, text.length)))?.groupValues?.get(1)

/** The usual durations, offered after "~": the ones that start with what is typed. */
fun durationSuggestions(typed: String): List<Duration> =
    listOf(15, 30, 60, 120).map { Duration.ofMinutes(it.toLong()) }
        .filter { typed.isEmpty() || durationToken(it).startsWith(typed, ignoreCase = true) }
