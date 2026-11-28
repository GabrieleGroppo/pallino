package com.gabriele.pallino.data.calendar

import java.time.LocalDateTime

/**
 * One time an event of a [calendar] of the phone happens (a repeating event has one for each). [start] and [end] are on
 * the phone's clock, [end] excluded; an [allDay] one goes from the start of [start]'s day to the start of [end]'s.
 * [color] is the event's own, else its calendar's (ARGB); [link] opens the event in the calendar app.
 */
data class CalendarEvent(
    val id: String,
    val calendar: CalendarId,
    val title: String,
    val start: LocalDateTime,
    val end: LocalDateTime,
    val allDay: Boolean = false,
    val location: String = "",
    val color: Int = 0,
    val link: String = "",
)
