package me.pallino.logic.add

/** Minutes from midnight, chosen by the user. */
data class DayParts(val morning: Int, val afternoon: Int, val evening: Int) {
    fun at(part: DayPart) = when (part) {
        DayPart.Morning -> morning
        DayPart.Afternoon -> afternoon
        DayPart.Evening -> evening
    }
}
