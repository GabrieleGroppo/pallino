package me.pallino.logic.notes

import java.time.LocalDate

/*
 * The note of a day: as a diary has a page for each. It is called by its date ("2026-12-23"), whatever is written in it,
 * so it is found again without anything else kept about it, on any phone and in a file.
 */

private val dayRe = Regex("""\d{4}-\d{2}-\d{2}""")

/** What the note of [day] is called. */
fun dayNoteTitle(day: LocalDate): String = day.toString()

/** The day of the note called [title]; null when it isn't one of a day. */
fun dayOfNote(title: String): LocalDate? = title.takeIf(dayRe::matches)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
