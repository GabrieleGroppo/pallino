package me.pallino.logic.tasks

import me.pallino.data.settings.DayParts
import me.pallino.logic.add.DayParts as CoreDayParts
import me.pallino.logic.dateWordFor
import me.pallino.logic.projectKey
import me.pallino.logic.tidy.textOnAdd
import java.time.LocalDateTime

/** Translate Android dates and preferences once, then let the shared Add parser check the preview. */
fun Tidied.textOnAdd(places: List<String> = emptyList(), now: LocalDateTime = LocalDateTime.now(), dayParts: DayParts = DayParts()): String =
    review.textOnAdd(written, places, now.localMinutes(),
        CoreDayParts(dayParts.morning.minutesOfDay(), dayParts.afternoon.minutesOfDay(), dayParts.evening.minutesOfDay()),
        addCalendar, { day, today -> dateWordFor(day.asDate(), today.asDate()) }, ::projectKey)
