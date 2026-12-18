@file:OptIn(ExperimentalJsExport::class)

import me.pallino.logic.add.Reminder
import me.pallino.logic.reminders.ReminderSchedule

/** Only plain JS values cross this boundary. Absolute values may exceed a signed 32-bit minute count. */
@JsExport
object TaskReminders {
    fun times(
        day: Int?, time: String, who: String, done: Boolean,
        at: Array<Double>, before: Array<Int>, lead: Int?,
    ): Array<Double> {
        val reminders = buildList {
            for (minute in at) add(Reminder.At(minute))
            for (minutes in before) add(Reminder.Before(minutes))
        }
        return ReminderSchedule.times(day, time, who, done, reminders, lead).toTypedArray()
    }

    fun deadlinePassed(day: Int?, time: String, now: Double): Boolean =
        ReminderSchedule.deadlinePassed(day, time, now)
}
