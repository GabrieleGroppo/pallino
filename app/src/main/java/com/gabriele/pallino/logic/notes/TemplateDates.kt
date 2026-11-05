package com.gabriele.pallino.logic.notes

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** How a note writes a day ("2026-11-05"), as "@date" does. */
val NOTE_DATE: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE

/** How a note writes a day and a time ("2026-11-05 14:30"), as "@datetime" does. */
val NOTE_DATE_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

/** The dates a note takes after "@", by name; no template can have these names. */
val NOTE_DATE_SHORTCUTS: Map<String, DateTimeFormatter> = linkedMapOf("date" to NOTE_DATE, "datetime" to NOTE_DATE_TIME)

// "@date" and "@datetime" as words of their own: not "@dates", "@date-night" or "x@date"
private val dateShortcutWritten = Regex("(?<![\\p{L}\\p{N}_@-])@(datetime|date)(?![\\p{L}\\p{N}_-])", RegexOption.IGNORE_CASE)

/**
 * A template's [text] as a note takes it at [now]: every "@date" and "@datetime" written in it becomes that day, or
 * that day and time, as if the shortcut had been picked while writing.
 */
fun fillTemplateDates(text: String, now: LocalDateTime): String =
    dateShortcutWritten.replace(text) { m -> now.format(NOTE_DATE_SHORTCUTS.getValue(m.groupValues[1].lowercase())) }
