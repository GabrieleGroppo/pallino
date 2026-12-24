package me.pallino.logic.tasks

import me.pallino.logic.durationLabel
import java.time.Duration

fun findDuration(text: String): Pair<Duration, IntRange>? =
    me.pallino.logic.add.findDuration(text)?.let { (minutes, range) -> Duration.ofMinutes(minutes.toLong()) to range }

fun durationLabel(d: Duration): String = durationLabel(d.toMinutes().toInt())

fun durationToken(d: Duration): String = me.pallino.logic.add.durationToken(d.toMinutes().toInt())

/** The usual durations, offered after "~": the ones that start with what is typed. */
fun durationSuggestions(typed: String): List<Duration> =
    listOf(15, 30, 60, 120).map { Duration.ofMinutes(it.toLong()) }
        .filter { typed.isEmpty() || durationToken(it).startsWith(typed, ignoreCase = true) }
