@file:OptIn(ExperimentalJsExport::class)

import me.pallino.logic.add.*

/** JS boundary. Collections become arrays and text offsets have an exclusive end. */
@JsExport
class AddReading(
    text: String, places: Array<String>, now: Double,
    morning: Int, afternoon: Int, evening: Int,
    yearOf: (Int) -> Int, dateOf: (Int, Int, Int) -> Int?,
    dateLabel: (Int) -> String, weekdayName: (Int) -> String,
) {
    private val p = TaskParse(text, places.asList(), now,
        AddCalendar(yearOf, dateOf, dateLabel, weekdayName), DayParts(morning, afternoon, evening))

    val title = p.title
    val dateWord = p.dateWord
    val dateSet = p.dateSet
    val dateVal = p.dateVal
    val day = p.day
    val time = p.time
    val taskTime = p.time?.let(::formatTime) ?: ""
    val deadlineWord = p.deadlineWord
    val deadlineSet = p.deadlineSet
    val deadlineAt = p.deadlineAt
    val deadlineVal = p.deadlineVal
    val deadline = p.deadlineDay
    val deadlineTime = p.deadlineAt?.let(::formatTime) ?: ""
    val durationMinutes = p.duration
    val prio = p.prio
    val prioVal = p.prioVal
    val projectToken = p.projectToken
    val tags = p.tags.toTypedArray()
    val tagsWritten = p.tagsWritten.toTypedArray()
    val tagVal = p.tagVal
    val who = p.who
    val whoVal = p.whoVal
    val assignedTo = p.assignedTo
    val location = p.location
    val locVal = p.locVal
    val chips = p.chips.toTypedArray()
    val unit = p.recurrence?.unit?.name
    val interval = p.recurrence?.interval ?: 1
    val fromCompletion = p.recurrence?.fromCompletion ?: false
    val reminders = p.reminders.map {
        when (it) {
            is Reminder.Before -> Alarm(true, it.minutes.toDouble())
            is Reminder.At -> Alarm(false, it.time)
        }
    }.toTypedArray()
    val marks = p.marks.map { (mark, range) -> Mark(mark.name, range.first, range.last + 1) }.toTypedArray()

    fun withDate(word: String?) = p.withDate(word)
    fun withTime(time: String?) = p.withTime(time)
    fun withoutDate() = p.withoutDate()
    fun withPrio(priority: Int?) = p.withPrio(priority)
    fun withDuration(minutes: Int?) = p.withDuration(minutes)
    fun withProject(slug: String?) = p.withProject(slug)
    fun withDeadline(day: String?, time: String?) = p.withDeadline(day, time)
    fun withReminder(token: String?) = p.withReminder(token)
    fun withRepeat(phrase: String?) = p.withRepeat(phrase)
    fun withTag(tag: String) = p.withTag(tag)
    fun withoutTag(tag: String) = p.withoutTag(tag)
    fun withPerson(mention: String?) = p.withPerson(mention)
    fun withPlace(place: String?) = p.withPlace(place)
}
