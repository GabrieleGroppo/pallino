package me.pallino.logic

import me.pallino.data.settings.DayPart
import me.pallino.logic.notes.TextEdit
import me.pallino.logic.tasks.addCalendar
import me.pallino.logic.tasks.epochDay
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale

// Existing call sites (Add, notes, voice and Tidy) all reach the same parser.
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

/** A place being typed after "at" right before the cursor ("at the li" → "li"), or null. */
fun placeAtCursor(text: String, cursor: Int): String? =
    PLACE_AT_CURSOR.find(text.substring(0, cursor.coerceIn(0, text.length)))?.groupValues?.get(1)

/**
 * Whether the cursor is in the first words after a ";" (";fri at "): an "at" there is the reminder's time, so
 * no known locations are offered for it.
 */
fun inReminderAtCursor(text: String, cursor: Int): Boolean =
    REMINDER_AT_CURSOR.containsMatchIn(text.substring(0, cursor.coerceIn(0, text.length)))

/** An & word being typed right before the cursor: what follows & so far, or null. */
fun projectTokenAtCursor(text: String, cursor: Int): String? =
    PROJECT_AT_CURSOR.find(text.substring(0, cursor.coerceIn(0, text.length)))?.groupValues?.get(1)

/** An @ word being typed right before the cursor: what follows @ so far (who the task is for), or null. */
fun personTokenAtCursor(text: String, cursor: Int): String? =
    PERSON_AT_CURSOR.find(text.substring(0, cursor.coerceIn(0, text.length)))?.groupValues?.get(1)

/** A # word being typed right before the cursor: what follows # so far (a tag), or null. */
fun tagTokenAtCursor(text: String, cursor: Int): String? =
    TAG_AT_CURSOR.find(text.substring(0, cursor.coerceIn(0, text.length)))?.groupValues?.get(1)

/**
 * [text] with [prefix] (";", "~", "@", "at ", "#") written at [cursor], set apart from the words around it: what
 * follows it is typed next, so the cursor is right after it.
 */
fun startToken(text: String, cursor: Int, prefix: String): TextEdit {
    val cut = cursor.coerceIn(0, text.length)
    val before = text.substring(0, cut).let { if (it.isEmpty() || it.last().isWhitespace()) it else "$it " }
    val after = text.substring(cut).let { if (it.isEmpty() || it.first().isWhitespace()) it else " $it" }
    return TextEdit(before + prefix + after, before.length + prefix.length)
}

/**
 * [text] without the [prefix] [startToken] wrote right before [cursor], when nothing was typed after it, and without
 * the space it was set apart with; null when it isn't there.
 */
fun dropEmptyToken(text: String, cursor: Int, prefix: String): TextEdit? {
    val cut = cursor.coerceIn(0, text.length)
    val before = text.substring(0, cut)
    if (!before.endsWith(prefix)) return null
    val after = text.substring(cut)
    val kept = before.dropLast(prefix.length).let { if (it.endsWith(" ") && (after.isEmpty() || after.first().isWhitespace())) it.dropLast(1) else it }
    return TextEdit(kept + after, kept.length)
}

fun String.cap(): String = replaceFirstChar { it.uppercase() }

fun dateWordLabel(word: String): String = addCalendar.dateWordLabel(word, LocalDate.now().epochDay())

/** The word to write for [day]: "today", "tomorrow", or "5/12" (day and month), which [dayOffset] reads back. */
fun dateWordFor(day: LocalDate, today: LocalDate = LocalDate.now()): String = when (day) {
    today -> "today"
    today.plusDays(1) -> "tomorrow"
    else -> {
        val short = "${day.dayOfMonth}/${day.monthValue}"
        if (today.plusDays(dayOffset(short, today).toLong()) == day) short else "$short/${day.year}"
    }
}

private val weekdayWord = Regex("^(?:mon|tue|wed|thu|fri|sat|sun|luned|marted|mercoled|gioved|venerd|sabato|domenica)")

// compiled once: the helpers below run at every key typed
private val SPACES = Regex("\\s+")
private val PLACE_AT_CURSOR = Regex("(?i)\\b(?:at|in)\\s+(?:the\\s+)?((?:[\\p{L}][\\p{L}\\p{N}' -]*)?)$")
private val REMINDER_AT_CURSOR = Regex("(?<!\\S);\\S*(?:\\s+\\S+){0,2}\\s+(?:at\\s+\\S*)?$")
private val PROJECT_AT_CURSOR = Regex("(?<![\\p{L}\\p{N}&])&([\\p{L}\\p{N}_-]*)$")
private val PERSON_AT_CURSOR = Regex("(?<!\\S)@([\\p{L}\\p{N}_]*)$")
private val TAG_AT_CURSOR = Regex("(?<![\\w#-])#([\\w-]*)$")

/**
 * Which of [words] (the days a menu offers: "tomorrow", "fri") is the one [written]: the same word, or the same
 * weekday ("friday", "venerdì" are "fri"), or else the first that falls on that day ("6/11" on a Thursday is
 * "tomorrow"); -1 for none. Only one, though tomorrow may be a Friday.
 */
fun dayChoice(written: String?, words: List<String>, today: LocalDate = LocalDate.now()): Int {
    val w = written?.lowercase()?.trim() ?: return -1
    val weekday = { s: String -> weekdayWord.containsMatchIn(s) }
    val same = words.indexOfFirst { it == w || (weekday(it) && weekday(w) && dayOffset(it, today) == dayOffset(w, today)) }
    if (same >= 0) return same
    val on = dayOffset(w, today)
    return words.indexOfFirst { dayOffset(it, today) == on }
}

/** "17:30", a time as it is written for a task ("at 17:30", "by fri 17:30"). */
fun timeWordFor(time: LocalTime): String = String.format(Locale.ROOT, "%d:%02d", time.hour, time.minute)

fun dayOffset(word: String, today: LocalDate = LocalDate.now()) = addCalendar.dayOffset(word, today.epochDay())

fun dayWordExists(word: String) = addCalendar.dayWordExists(word.trim())

fun formatTime(raw: String) = me.pallino.logic.add.formatTime(raw)

fun italianTime(hour: Int, minute: Int?, part: String?) = me.pallino.logic.add.italianTime(hour, minute, part)
