package me.pallino.logic.pool

import me.pallino.data.Reminder
import me.pallino.data.SpaceId
import me.pallino.data.Task
import me.pallino.data.TaskId
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime

/** A task as the whole line it could be written in, its place and its reminders too. */
class TaskLineTest {
    private val now = LocalDateTime.of(2026, 12, 23, 9, 0)
    private val task = Task(TaskId("t"), SpaceId(""), "Call Luca", day = now.toLocalDate().plusDays(1), time = "6:00 PM")
    private fun whole(t: Task) = wholeLineOf(t, "Charity dinner", "Marta", now) { PoolLine(it, now) }

    @Test fun thePlaceAndTheRemindersAreInIt() {
        val at = now.plusDays(2).withHour(8)
        val all = task.copy(who = "Marta", location = "Library", deadline = now.toLocalDate().plusDays(3), reminders = listOf(Reminder.Before(90), Reminder.Before(120), Reminder.Before(2880), Reminder.At(at)))
        val line = whole(all)
        assertEquals("Call Luca tomorrow 18:00 #Charity-dinner @Marta at Library by saturday ;90m ;2h ;2d ;friday 8:00", line.text)
        assertEquals(all.reminders, line.task(SpaceId("")).reminders)
        assertEquals("Library", line.task(SpaceId("")).location)
        // and the task is again what it was
        assertEquals(all, all.changed(line, line))
    }

    @Test fun whatWouldBeReadAsSomethingElseIsLeftOut() {
        val before = task.copy(location = "7 Gold Street")
        val line = whole(before)
        assertEquals("Call Luca tomorrow 18:00 #Charity-dinner", line.text)
        // and stays as it is when the rest changes
        assertEquals("7 Gold Street", before.changed(line, PoolLine(line.text.replace("Luca", "Lucas"), now)).location)
    }
}
