package me.pallino.logic.pool

import me.pallino.data.notes.NoteHeader
import me.pallino.logic.mondayOf
import me.pallino.logic.notes.lastWrittenFirst
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** When a note was last written: what the notes are divided by. [month] is only of those before this week. */
data class NoteWhen(val time: Time, val month: YearMonth? = null) {
    enum class Time { Today, Yesterday, ThisWeek, Month, /** From before it was kept. */ Unknown }
}

/** The notes by when they were last written, the last one first. */
fun List<NoteHeader>.byWhen(today: LocalDate, zone: ZoneId): Map<NoteWhen, List<NoteHeader>> = lastWrittenFirst().groupBy { n ->
    val day = (n.updatedAt ?: n.createdAt)?.atZone(zone)?.toLocalDate()
    when {
        day == null -> NoteWhen(NoteWhen.Time.Unknown)
        day >= today -> NoteWhen(NoteWhen.Time.Today)
        day == today.minusDays(1) -> NoteWhen(NoteWhen.Time.Yesterday)
        day >= mondayOf(today) -> NoteWhen(NoteWhen.Time.ThisWeek)
        else -> NoteWhen(NoteWhen.Time.Month, YearMonth.from(day))
    }
}
