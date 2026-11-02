package com.gabriele.pallino.data.settings

import java.time.LocalTime

/** A part of the day a task can be written for: "tomorrow morning", "this afternoon", "domani sera". */
enum class DayPart { Morning, Afternoon, Evening }

/** The time each [DayPart] gives a task written with no time of its own; changed in Profile. */
data class DayParts(
    val morning: LocalTime = LocalTime.of(10, 0),
    val afternoon: LocalTime = LocalTime.of(16, 0),
    val evening: LocalTime = LocalTime.of(21, 0),
) {
    fun at(part: DayPart): LocalTime = when (part) {
        DayPart.Morning -> morning
        DayPart.Afternoon -> afternoon
        DayPart.Evening -> evening
    }

    fun with(part: DayPart, time: LocalTime): DayParts = when (part) {
        DayPart.Morning -> copy(morning = time)
        DayPart.Afternoon -> copy(afternoon = time)
        DayPart.Evening -> copy(evening = time)
    }

    /** "10:00 16:00 21:00", as saved. */
    fun encode(): String = DayPart.entries.joinToString(" ") { at(it).toString() }

    companion object {
        /** What [encode] wrote; the defaults when nothing (or something unreadable) is saved. */
        fun read(value: String?): DayParts {
            val times = value?.trim()?.split(Regex("\\s+"))?.map { runCatching { LocalTime.parse(it) }.getOrNull() }
            if (times == null || times.size != DayPart.entries.size || times.any { it == null }) return DayParts()
            return DayParts(times[0]!!, times[1]!!, times[2]!!)
        }
    }
}
