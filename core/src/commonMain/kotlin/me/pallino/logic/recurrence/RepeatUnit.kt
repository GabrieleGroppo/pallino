// Adapted from Pallino Android (a591c29), AGPL-3.0-or-later. See LICENSE.
package me.pallino.logic.recurrence

/** Calendar periods, or Monday to Friday. */
enum class RepeatUnit(val label: String) { Day("day"), Week("week"), Month("month"), Year("year"), Weekday("weekday") }
