package me.pallino.logic.tasks

import me.pallino.data.SpaceId
import me.pallino.data.Task
import me.pallino.data.TaskId
import me.pallino.data.settings.DayParts
import me.pallino.logic.add.DayParts as CoreDayParts
import me.pallino.logic.add.TaskParse as CoreParse
import me.pallino.logic.add.formatTime
import java.time.Duration
import java.time.LocalDateTime

/** Android's existing Add API over one shared reading of the text. */
class TaskParse(
    src: String,
    /** Places known by name, which the shared reading takes: Pallino keeps none, its shared cases have some. */
    places: List<String> = emptyList(),
    now: LocalDateTime = LocalDateTime.now(),
    dayParts: DayParts = DayParts(),
) {
    private val parsed = CoreParse(
        src, places, now.localMinutes(), addCalendar,
        CoreDayParts(dayParts.morning.minutesOfDay(), dayParts.afternoon.minutesOfDay(), dayParts.evening.minutesOfDay()),
    )

    val duration = parsed.duration?.let { Duration.ofMinutes(it.toLong()) }
    val recurrence = parsed.recurrence?.asRecurrence()
    val reminders = parsed.reminders.map { it.asReminder() }
    val dateSet = parsed.dateSet
    val dateWord = parsed.dateWord
    val time = parsed.time
    val dateVal = parsed.dateVal
    val prio = parsed.prio
    val prioVal = parsed.prioVal
    val projectToken = parsed.projectToken
    val tags = parsed.tags
    val tagsWritten = parsed.tagsWritten
    val tagVal = parsed.tagVal
    val who = parsed.who
    val whoVal = parsed.whoVal
    val deadlineSet = parsed.deadlineSet
    val deadlineWord = parsed.deadlineWord
    val deadlineVal = parsed.deadlineVal
    val deadlineAt = parsed.deadlineAt
    val location = parsed.location
    val locVal = parsed.locVal
    val chips = parsed.chips
    val marks get() = parsed.marks

    fun withDate(word: String?) = parsed.withDate(word)
    fun withTime(t: String?) = parsed.withTime(t)
    fun withoutDate() = parsed.withoutDate()
    fun withPrio(p: Int?) = parsed.withPrio(p)
    fun withDuration(d: Duration?) = parsed.withDuration(d?.toMinutes()?.toInt())
    fun withProject(slug: String?) = parsed.withProject(slug)
    fun withDeadline(day: String?, time: String? = null) = parsed.withDeadline(day, time)
    fun withReminder(token: String?) = parsed.withReminder(token)
    fun withRepeat(phrase: String?) = parsed.withRepeat(phrase)
    fun withTag(tag: String) = parsed.withTag(tag)
    fun withoutTag(tag: String) = parsed.withoutTag(tag)
    fun withPerson(mention: String?) = parsed.withPerson(mention)
    fun withPlace(place: String?) = parsed.withPlace(place)

    fun toTask(space: SpaceId): Task = Task(
        id = TaskId(""),
        space = space,
        title = parsed.title,
        day = parsed.day?.asDate(),
        time = time?.let(::formatTime).orEmpty(),
        deadline = parsed.deadlineDay?.asDate(),
        deadlineTime = deadlineAt?.let(::formatTime).orEmpty(),
        prio = prio ?: 4,
        duration = duration,
        tags = tags,
        who = parsed.assignedTo,
        location = locVal,
        reminders = reminders,
        recurrence = recurrence,
    )

    companion object {
        const val DW = CoreParse.DW
        const val PROJECT_RE = CoreParse.PROJECT_RE
        val PRIO_NAMES = CoreParse.PRIO_NAMES
    }
}
