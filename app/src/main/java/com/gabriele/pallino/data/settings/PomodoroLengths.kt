package com.gabriele.pallino.data.settings

import java.time.Duration

/** How long a pomodoro's focus and the break after it last, in minutes; set on Focus's Pomodoro page. */
data class PomodoroLengths(val focusMinutes: Int = DEFAULT_FOCUS, val breakMinutes: Int = DEFAULT_BREAK) {
    val focus: Duration get() = Duration.ofMinutes(focusMinutes.toLong())
    val pause: Duration get() = Duration.ofMinutes(breakMinutes.toLong())

    /** Focus [by] steps of [FOCUS_STEP] minutes longer (or shorter), within [FOCUS_RANGE]. */
    fun focusBy(by: Int): PomodoroLengths = copy(focusMinutes = (focusMinutes + by * FOCUS_STEP).coerceIn(FOCUS_RANGE))

    /** The break [by] minutes longer (or shorter), within [BREAK_RANGE]. */
    fun breakBy(by: Int): PomodoroLengths = copy(breakMinutes = (breakMinutes + by).coerceIn(BREAK_RANGE))

    /** "25 5", as saved. */
    fun encode(): String = "$focusMinutes $breakMinutes"

    companion object {
        const val DEFAULT_FOCUS = 25
        const val DEFAULT_BREAK = 5
        const val FOCUS_STEP = 5
        val FOCUS_RANGE = 5..180
        val BREAK_RANGE = 1..60

        /** What [encode] wrote; the defaults when nothing (or something unreadable or out of range) is saved. */
        fun read(value: String?): PomodoroLengths {
            val minutes = value?.trim()?.split(Regex("\\s+"))?.map { it.toIntOrNull() }
            if (minutes == null || minutes.size != 2) return PomodoroLengths()
            val (focus, pause) = minutes
            if (focus == null || pause == null || focus !in FOCUS_RANGE || pause !in BREAK_RANGE) return PomodoroLengths()
            return PomodoroLengths(focus, pause)
        }
    }
}
