package com.gabriele.pallino.data.calendar

/**
 * A calendar the phone keeps: one of an account (Google, Exchange…) or of the phone alone. [account] is whose it is,
 * [color] the colour the calendar app gives it (ARGB).
 */
data class PhoneCalendar(
    val id: CalendarId,
    val name: String,
    val account: String,
    val color: Int,
)
