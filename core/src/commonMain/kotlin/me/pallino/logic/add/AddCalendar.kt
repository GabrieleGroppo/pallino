// Adapted from Pallino Android (a591c29), AGPL-3.0-or-later. See LICENSE.
package me.pallino.logic.add

internal const val NUMERIC_DAY = "(?<![\\p{N}/])\\d{1,2}/\\d{1,2}(?:/\\d{4})?(?![\\p{N}/])"
private val dayMonth = Regex("(\\d{1,2})/(\\d{1,2})(?:/(\\d{4}))?")
private val spaces = Regex("\\s+")
private val nextWord = Regex("^next\\s+|^(?:il\\s+|la\\s+)?prossim[oa]\\s+|\\s+prossim[oa]$")

// ISO weekday (Monday = 1). Epoch day zero was Thursday.
internal fun dayOfWeek(day: Int) = (day + 3).mod(7) + 1

/** Calendar primitives belong to the host. A day is counted from 1970-01-01 in local time. */
class AddCalendar(
    val yearOf: (Int) -> Int,
    val dateOf: (Int, Int, Int) -> Int?,
    val dateLabel: (Int) -> String,
    val weekdayName: (Int) -> String,
) {
    fun dayWordExists(word: String): Boolean {
        val m = dayMonth.matchEntire(word) ?: return true
        // Without an explicit year, 29 February is valid.
        return dateOf(m.groupValues[3].toIntOrNull() ?: 2024, m.groupValues[2].toInt(), m.groupValues[1].toInt()) != null
    }

    fun dateWordLabel(word: String, today: Int): String {
        if (!dayMonth.matches(word)) return word.cap()
        val day = today + dayOffset(word, today)
        val year = yearOf(day)
        return dateLabel(day) + if (year != yearOf(today)) " $year" else ""
    }

    fun dayOffset(word: String, today: Int): Int {
        val w = word.lowercase().trim().replace(spaces, " ")
        when {
            w == "today" || w == "tonight" || w == "oggi" || w == "stasera" || w == "stanotte" -> return 0
            w == "tomorrow" || w == "domani" -> return 1
            w == "dopodomani" -> return 2
            w == "next week" || w.contains("settimana") -> return 7
        }
        dayMonth.matchEntire(w)?.let { m ->
            val day = m.groupValues[1].toInt()
            val month = m.groupValues[2].toInt()
            m.groupValues[3].toIntOrNull()?.let { return (dateOf(it, month, day) ?: today) - today }
            val year = yearOf(today)
            for (at in year..year + 4) {
                val date = dateOf(at, month, day) ?: continue
                if (date >= today) return date - today
            }
            return 0
        }
        val next = nextWord.find(w)
        val day = if (next == null) w else w.removeRange(next.range).trim()
        val dow = when (day.take(3)) {
            "mon", "lun" -> 1
            "tue", "mar" -> 2
            "wed", "mer" -> 3
            "thu", "gio" -> 4
            "fri", "ven" -> 5
            "sat", "sab" -> 6
            "sun", "dom" -> 7
            else -> return 0
        }
        val ahead = (dow - dayOfWeek(today) + 7) % 7
        return if (next != null && ahead == 0) 7 else ahead
    }
}
