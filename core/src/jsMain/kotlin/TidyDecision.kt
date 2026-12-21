@file:OptIn(ExperimentalJsExport::class)

import me.pallino.logic.add.AddCalendar
import me.pallino.logic.add.DayParts
import me.pallino.logic.tidy.Reading
import me.pallino.logic.tidy.TidyReview
import me.pallino.logic.tidy.textOnAdd
import me.pallino.logic.tidy.tidyDay

@JsExport
fun resolveTidyDay(day: Int?, time: Int?, repeatStart: Int?, today: Int) =
    tidyDay(day, time, repeatStart, today)

@JsExport
class TidyReading(
    title: String, day: Int?, time: Int?, deadline: Int?, deadlineTime: Int?, priority: Int?,
    location: String?, space: String?, project: String?,
) {
    internal val reading = Reading(title, day, time, deadline, deadlineTime, priority, location, space, project)
}

@JsExport
class TidyDecision(
    rules: TidyReading, ai: TidyReading, spaceKnown: Boolean,
    sameSpaceName: (String, String) -> Boolean, sameProjectName: (String, String) -> Boolean,
) {
    private val review = TidyReview(rules.reading, ai.reading, spaceKnown, sameSpaceName, sameProjectName)
    val disagreements = review.disagreements.map { it.name }.toTypedArray()
    val retitled = review.retitled
    fun changes(aiWins: Boolean) = review.changes(aiWins)
    fun movesProject(aiWins: Boolean) = review.movesProject(aiWins)

    fun textOnAdd(
        written: String, places: Array<String>, now: Double, morning: Int, afternoon: Int, evening: Int,
        yearOf: (Int) -> Int, dateOf: (Int, Int, Int) -> Int?, dateLabel: (Int) -> String, weekdayName: (Int) -> String,
        dateWordFor: (Int, Int) -> String, projectKey: (String) -> String,
    ) = review.textOnAdd(written, places.asList(), now, DayParts(morning, afternoon, evening),
        AddCalendar(yearOf, dateOf, dateLabel, weekdayName), dateWordFor, projectKey)
}
