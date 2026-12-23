package me.pallino.ui.notes

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import me.pallino.logic.notes.dayOfNote

private val DAY = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ENGLISH)
private val DAY_OF_A_YEAR = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.ENGLISH)

/** What a note called [title] is called where it is shown: the note of a day by that day, with its year when it isn't [today]'s. */
fun noteName(title: String, today: LocalDate): String =
    dayOfNote(title)?.let { it.format(if (it.year == today.year) DAY else DAY_OF_A_YEAR) } ?: title
