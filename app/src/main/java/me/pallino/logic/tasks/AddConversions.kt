package me.pallino.logic.tasks

import me.pallino.data.Recurrence
import me.pallino.data.Reminder
import me.pallino.data.RepeatUnit
import me.pallino.logic.add.AddCalendar
import me.pallino.logic.add.Recurrence as CoreRecurrence
import me.pallino.logic.add.Reminder as CoreReminder
import me.pallino.logic.dateLabel
import java.time.DateTimeException
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.TextStyle
import java.util.Locale

// Wall-clock minutes, independent of the device zone or daylight saving transitions.
internal fun LocalDate.epochDay() = toEpochDay().toInt()
internal fun Int.asDate(): LocalDate = LocalDate.ofEpochDay(toLong())
internal fun LocalTime.minutesOfDay() = hour * 60 + minute
internal fun LocalDateTime.localMinutes() = toLocalDate().toEpochDay() * 1440.0 + toLocalTime().minutesOfDay()

internal val addCalendar = AddCalendar(
    yearOf = { it.asDate().year },
    dateOf = { year, month, day ->
        try {
            LocalDate.of(year, month, day).epochDay()
        } catch (_: DateTimeException) {
            null
        }
    },
    dateLabel = { dateLabel(it.asDate()) },
    weekdayName = { it.asDate().dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH) },
)

internal fun CoreReminder.asReminder(): Reminder = when (this) {
    is CoreReminder.Before -> Reminder.Before(minutes)
    is CoreReminder.At -> {
        val day = Math.floorDiv(time.toLong(), 1440L)
        Reminder.At(LocalDate.ofEpochDay(day).atStartOfDay().plusMinutes(time.toLong() - day * 1440L))
    }
}

internal fun CoreRecurrence.asRecurrence() =
    Recurrence(RepeatUnit.valueOf(unit.name), interval, fromCompletion, anchorDay)
