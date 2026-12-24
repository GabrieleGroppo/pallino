package me.pallino.logic

import me.pallino.data.settings.DayPart
import me.pallino.logic.tasks.addCalendar
import me.pallino.logic.tasks.epochDay
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale

// Existing call sites (the line, notes and voice) all reach the same parser.
typealias TaskParse = me.pallino.logic.tasks.TaskParse

fun dayPartOf(word: String?): DayPart? = me.pallino.logic.add.dayPartOf(word)?.let { DayPart.valueOf(it.name) }

fun prioMarks(p: Int) = me.pallino.logic.add.prioMarks(p)

fun prioLabel(p: Int) = me.pallino.logic.add.prioLabel(p)

/** "Charity dinner", "&charity-dinner" and "CharityDinner" are the same project. */
fun projectKey(name: String): String = name.lowercase().filter { it.isLetterOrDigit() }

/** "Charity dinner" → "Charity-dinner", to write after &. */
fun projectSlug(name: String): String = name.trim().replace(SPACES, "-")

/** A project name from what was typed after &: "charity-dinner" → "Charity dinner". */
fun projectNameFrom(token: String): String = token.replace('-', ' ').replace('_', ' ').trim().cap()

fun String.cap(): String = replaceFirstChar { it.uppercase() }

fun dateWordLabel(word: String): String = addCalendar.dateWordLabel(word, LocalDate.now().epochDay())

// compiled once: the helpers below run at every key typed
private val SPACES = Regex("\\s+")

/** "17:30", a time as it is written for a task ("at 17:30", "by fri 17:30"). */
fun timeWordFor(time: LocalTime): String = String.format(Locale.ROOT, "%d:%02d", time.hour, time.minute)

fun dayOffset(word: String, today: LocalDate = LocalDate.now()) = addCalendar.dayOffset(word, today.epochDay())

fun dayWordExists(word: String) = addCalendar.dayWordExists(word.trim())

fun formatTime(raw: String) = me.pallino.logic.add.formatTime(raw)

fun italianTime(hour: Int, minute: Int?, part: String?) = me.pallino.logic.add.italianTime(hour, minute, part)
