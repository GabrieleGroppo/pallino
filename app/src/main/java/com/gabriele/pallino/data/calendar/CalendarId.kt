package com.gabriele.pallino.data.calendar

/**
 * A calendar of the phone: the same after a restart, and on another phone too when its account syncs it (a backup
 * restored there keeps the choice of the calendars shown). Only the calendar's implementation reads it.
 */
@JvmInline
value class CalendarId(val value: String)
