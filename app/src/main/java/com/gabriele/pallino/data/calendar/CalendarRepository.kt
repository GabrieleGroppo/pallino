package com.gabriele.pallino.data.calendar

import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/**
 * The calendars of the phone and their events, read only: what Timeline shows beside the tasks. Pallino reads them
 * only once the user lets it; until then there is nothing.
 */
interface CalendarRepository {
    /** Whether the user lets Pallino read the phone's calendars. */
    fun observeAccess(): Flow<Boolean>

    /** The phone's calendars, by account and then by name; none without access. */
    fun observeCalendars(): Flow<List<PhoneCalendar>>

    /**
     * The events of [calendars] from the start of [from] to the end of [to], those that began earlier and go on into
     * them too, the earliest first. Those cancelled or that the user declined aren't there. None without access.
     */
    fun observeEvents(calendars: Set<CalendarId>, from: LocalDate, to: LocalDate): Flow<List<CalendarEvent>>

    /** Reads access, the calendars and the events again: the user may have allowed or refused it meanwhile. */
    fun refresh()
}
