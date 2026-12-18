package me.pallino.data

import org.json.JSONObject
import me.pallino.logic.recurrence.HabitProgress as SharedHabit
import me.pallino.logic.recurrence.Recurrence as SharedRule
import me.pallino.logic.recurrence.RecurrenceCalendar
import me.pallino.logic.recurrence.visibleStreak
import me.pallino.logic.tasks.asDate
import me.pallino.logic.tasks.epochDay
import java.time.LocalDate
import java.time.YearMonth

typealias RepeatUnit = me.pallino.logic.recurrence.RepeatUnit

private val calendar = RecurrenceCalendar(
    monthIndex = { it.asDate().let { date -> date.year * 12 + date.monthValue - 1 } },
    dayOfMonth = { it.asDate().dayOfMonth },
    inMonth = { index, day ->
        val month = YearMonth.of(index.floorDiv(12), index.mod(12) + 1)
        month.atDay(minOf(day, month.lengthOfMonth())).epochDay()
    },
)

/** [fromCompletion] is Todoist's `every!`; otherwise the next date follows the scheduled date. */
data class Recurrence(
    val unit: RepeatUnit = RepeatUnit.Day,
    val interval: Int = 1,
    val fromCompletion: Boolean = false,
    /** Keeps the 31st (and February 29) after a shorter month. Filled in when the rule is saved. */
    val anchorDay: Int? = null,
) {
    private val rule = SharedRule(unit, interval, fromCompletion, anchorDay)
    val label: String get() = rule.label

    fun first(today: LocalDate): LocalDate = rule.first(today.epochDay()).asDate()

    fun next(scheduled: LocalDate, completed: LocalDate): LocalDate =
        rule.next(scheduled.epochDay(), completed.epochDay(), calendar).asDate()

    internal fun complete(scheduled: LocalDate, today: LocalDate, previous: HabitProgress) =
        rule.complete(scheduled.epochDay(), today.epochDay(), previous.shared(), calendar)
}

/** Bounded habit statistics: completing a habit never accumulates extra task rows. */
data class HabitProgress(
    val total: Int = 0,
    val streak: Int = 0,
    val best: Int = 0,
    val lastCompleted: LocalDate? = null,
    val lastScheduled: LocalDate? = null,
) {
    internal fun shared() = SharedHabit(total, streak, best, lastCompleted?.epochDay(), lastScheduled?.epochDay())
}

internal fun SharedHabit.asHabit() =
    HabitProgress(total, streak, best, lastCompleted?.asDate(), lastScheduled?.asDate())

fun Task.currentStreak(today: LocalDate): Int = visibleStreak(habit.streak, day?.epochDay(), done, today.epochDay())

/** JSON shared by SQLite and backups; missing fields in older files mean an ordinary task. */
object RecurrenceCodec {
    fun json(r: Recurrence): JSONObject = JSONObject().put("unit", r.unit.name).put("interval", r.interval)
        .put("fromCompletion", r.fromCompletion).put("anchorDay", r.anchorDay ?: JSONObject.NULL)

    fun read(o: JSONObject?): Recurrence? = o?.let {
        runCatching {
            Recurrence(RepeatUnit.valueOf(it.getString("unit")), it.optInt("interval", 1), it.optBoolean("fromCompletion"),
                if (it.isNull("anchorDay")) null else it.getInt("anchorDay"))
        }.getOrNull()
    }

    fun encode(r: Recurrence?): String = r?.let { json(it).toString() }.orEmpty()
    fun decode(text: String): Recurrence? = runCatching { read(JSONObject(text)) }.orNullLogged("reading a recurrence")
}

object HabitCodec {
    fun json(h: HabitProgress): JSONObject = JSONObject().put("total", h.total).put("streak", h.streak).put("best", h.best)
        .put("lastCompleted", h.lastCompleted?.toString() ?: JSONObject.NULL)
        .put("lastScheduled", h.lastScheduled?.toString() ?: JSONObject.NULL)

    fun read(o: JSONObject?): HabitProgress = o?.let {
        runCatching {
            HabitProgress(it.optInt("total").coerceAtLeast(0), it.optInt("streak").coerceAtLeast(0), it.optInt("best").coerceAtLeast(0),
                if (it.isNull("lastCompleted")) null else LocalDate.parse(it.getString("lastCompleted")),
                if (it.isNull("lastScheduled")) null else LocalDate.parse(it.getString("lastScheduled")))
        }.getOrDefault(HabitProgress())
    } ?: HabitProgress()

    fun encode(h: HabitProgress): String = json(h).toString()
    fun decode(text: String): HabitProgress = runCatching { read(JSONObject(text)) }.getOrDefault(HabitProgress())
}
