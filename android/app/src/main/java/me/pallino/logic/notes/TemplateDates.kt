package me.pallino.logic.notes

import java.time.format.DateTimeFormatter

/** How a note writes a day ("2026-11-05"), as "@date" does. */
val NOTE_DATE: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE

/** How a note writes a day and a time ("2026-11-05 14:30"), as "@datetime" does. */
val NOTE_DATE_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

/** The dates a note takes after "@", by name. */
val NOTE_DATE_SHORTCUTS: Map<String, DateTimeFormatter> = linkedMapOf("date" to NOTE_DATE, "datetime" to NOTE_DATE_TIME)
