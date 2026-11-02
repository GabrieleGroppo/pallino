package com.gabriele.pallino.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Started by hand: kept in Room and in backups, put back to do by completing, snoozing and moving later. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TaskStatusTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test fun aTaskStartedByHandIsKeptAndCanGoBackToDo() {
        val db = testPersistence(context)
        val s = editor(db)
        val t = s.addTask(Task(tid(0), sid(0), "Write the report"))
        s.setStarted(t.id, true)
        assertTrue(editor(db).task(t.id)!!.started)
        s.setStarted(t.id, false)
        assertFalse(editor(db).task(t.id)!!.started)
    }

    @Test fun completingPutsItBackAndADoneTaskCantBeStarted() {
        val s = editor()
        val t = s.addTask(Task(tid(0), sid(0), "Write the report", started = true))
        s.setDone(t.id)
        assertFalse(s.task(t.id)!!.started)
        s.setStarted(t.id, true)
        assertFalse(s.task(t.id)!!.started)
        s.toggleTask(t.id) // reopened: to do
        assertFalse(s.task(t.id)!!.done)
        assertFalse(s.task(t.id)!!.started)
    }

    @Test fun theNextOccurrenceOfAHabitAndItsSubtasksStartToDo() {
        val s = editor()
        val t = s.addTask(Task(tid(0), sid(0), "Run", day = inDays(0), recurrence = Recurrence(), started = true))
        val sub = s.addSubtask(t.id, Task(tid(0), sid(0), "Stretch", started = true))!!
        s.setDone(t.id)
        assertEquals(inDays(1), s.task(t.id)!!.day)
        assertFalse(s.task(t.id)!!.started)
        assertFalse(s.task(sub.id)!!.started)
    }

    @Test fun snoozingOrMovingLaterPutsItBackToDo() {
        val s = editor()
        val a = s.addTask(Task(tid(0), sid(0), "Call the bank", day = inDays(0), time = "3:00 PM", started = true))
        s.moveToTomorrow(a.id)
        assertFalse(s.task(a.id)!!.started)

        val b = s.addTask(Task(tid(0), sid(0), "Read", day = inDays(0), time = "3:00 PM", started = true))
        s.updateTask(s.task(b.id)!!.copy(time = "5:00 PM")) // later the same day
        assertFalse(s.task(b.id)!!.started)

        val c = s.addTask(Task(tid(0), sid(0), "Plan", started = true))
        s.updateTask(s.task(c.id)!!.copy(day = inDays(2))) // dated, for later
        assertFalse(s.task(c.id)!!.started)
    }

    @Test fun movingEarlierOrChangingSomethingElseKeepsItAndTheSameChangeCanStartIt() {
        val s = editor()
        val a = s.addTask(Task(tid(0), sid(0), "Read", day = inDays(2), time = "3:00 PM", started = true))
        s.updateTask(s.task(a.id)!!.copy(day = inDays(1)))
        assertTrue(s.task(a.id)!!.started)
        s.updateTask(s.task(a.id)!!.copy(title = "Read chapter 3", day = null))
        assertTrue(s.task(a.id)!!.started)

        val b = s.addTask(Task(tid(0), sid(0), "Plan"))
        s.updateTask(s.task(b.id)!!.copy(day = inDays(3), started = true)) // the editor: moved and started at once
        assertTrue(s.task(b.id)!!.started)
    }

    @Test fun theBackupKeepsItAndAnOlderOneHasNone() {
        val t = Task(tid(3), sid(0), "Write the report", started = true)
        val json = Backup.taskJson(t)
        assertEquals(t, Backup.taskFrom(json))
        assertFalse(Backup.taskJson(t.copy(started = false)).has("started")) // written only when started
        json.remove("started")
        assertFalse(Backup.taskFrom(json).started)
    }
}
