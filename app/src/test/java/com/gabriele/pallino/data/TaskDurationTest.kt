package com.gabriele.pallino.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Duration

/** How long a task takes: kept in Room and in backups, by the next occurrence of a habit too. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TaskDurationTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test fun keptInRoomAndByTheNextOccurrence() {
        val db = testPersistence(context)
        val s = editor(db)
        val t = s.addTask(Task(tid(0), sid(0), "Run", day = inDays(0), time = "7:00 AM", duration = Duration.ofMinutes(45), recurrence = Recurrence()))
        assertEquals(Duration.ofMinutes(45), editor(db).task(t.id)!!.duration)
        s.setDone(t.id)
        assertEquals(inDays(1), s.task(t.id)!!.day)
        assertEquals(Duration.ofMinutes(45), editor(db).task(t.id)!!.duration)
        s.updateTask(s.task(t.id)!!.copy(duration = null))
        assertNull(editor(db).task(t.id)!!.duration)
    }

    @Test fun theBackupKeepsItAndAnOlderOneHasNone() {
        val t = Task(tid(3), sid(0), "Revise chapter 3", duration = Duration.ofMinutes(90))
        val json = Backup.taskJson(t)
        assertEquals(90L, json.getLong("durationMinutes"))
        assertEquals(t, Backup.taskFrom(json))
        assertFalse(Backup.taskJson(t.copy(duration = null)).has("durationMinutes")) // written only when there is one
        json.remove("durationMinutes")
        assertNull(Backup.taskFrom(json).duration)
        assertNull(Backup.taskFrom(json.put("durationMinutes", 0)).duration)
        assertNull(Backup.taskFrom(json.put("durationMinutes", 5000)).duration)
    }
}
