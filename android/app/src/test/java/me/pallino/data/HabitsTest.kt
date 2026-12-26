package me.pallino.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import me.pallino.logic.reminderTime
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Clock
import java.time.ZoneOffset
import java.time.LocalDate
import java.time.LocalDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class HabitsTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test fun completeFromAnyEntryPointKeepsOneTaskAndReschedulesReminders() {
        val store = editor()
        val t = store.addTask(Task(tid(0), sid(0), "Read", day = inDays(-8), time = "9:00 AM", recurrence = Recurrence(RepeatUnit.Day, 3),
            reminders = listOf(Reminder.Before(60), Reminder.At(LocalDateTime.now().plusHours(1)))))
        store.setDone(t.id) // also the notification's Done action
        val next = store.task(t.id)!!
        assertFalse(next.done)
        assertEquals(inDays(1), next.day)
        assertEquals(1, store.tasks.size)
        assertEquals(1, next.habit.total)
        assertEquals(listOf(Reminder.Before(60)), next.reminders)
        assertEquals("9:00 AM", next.time)
        assertEquals(LocalDate.now().plusDays(1).atTime(8, 0), reminderTime(next.reminders.single(), next))
        store.toggleTask(t.id)
        assertEquals(inDays(4), store.task(t.id)!!.day)
        assertEquals(2, store.task(t.id)!!.habit.total)
    }

    @Test fun streaksResetAfterAMissedOccurrenceAndUndoRestoresAllState() {
        val today = LocalDate.now()
        val store = editor()
        val history = HabitProgress(5, 3, 4, today.minusDays(1), today.minusDays(1))
        val t = store.addTask(Task(tid(0), sid(0), "Walk", day = inDays(0), recurrence = Recurrence(), habit = history))
        store.toggleTask(t.id)
        assertEquals(4, store.task(t.id)!!.habit.streak)
        assertEquals(6, store.task(t.id)!!.habit.total)
        store.restoreTasks(listOf(t))
        assertEquals(t, store.task(t.id))
        store.updateTask(t.copy(day = inDays(-1), habit = history.copy(lastScheduled = today.minusDays(3), lastCompleted = today.minusDays(3))))
        assertEquals(0, store.task(t.id)!!.currentStreak(LocalDate.now()))
        store.setDone(t.id)
        assertEquals(1, store.task(t.id)!!.habit.streak)
        assertEquals(4, store.task(t.id)!!.habit.best)
    }

    @Test fun recurringParentResetsSubtasksAndSnapshotUndoesTheWholeTree() {
        val store = editor()
        val parent = store.addTask(Task(tid(0), sid(0), "Clean", day = inDays(0), recurrence = Recurrence(RepeatUnit.Week)))
        val child = store.addSubtask(parent.id, Task(tid(0), sid(0), "Kitchen", day = inDays(0)))!!
        val doneChild = store.addSubtask(parent.id, Task(tid(0), sid(0), "Bathroom", done = true))!!
        val independent = store.addSubtask(parent.id, Task(tid(0), sid(0), "Water plants", day = inDays(0), recurrence = Recurrence()))!!
        val before = store.tasks.toList()
        store.completeTree(parent.id)
        assertEquals(inDays(7), store.task(parent.id)!!.day)
        assertEquals(inDays(7), store.task(child.id)!!.day)
        assertFalse(store.task(child.id)!!.done)
        assertFalse(store.task(doneChild.id)!!.done)
        assertEquals(inDays(1), store.task(independent.id)!!.day)
        assertEquals(1, store.task(independent.id)!!.habit.total)
        store.restoreTasks(before)
        assertEquals(before, store.tasks.toList())
    }

    @Test fun monthEndTreeSurvivesTwoReopensAndUndo() {
        val jan = LocalDate.of(2027, 1, 31)
        val feb = LocalDate.of(2027, 2, 28)
        fun clock(day: LocalDate) = Clock.fixed(day.atStartOfDay().toInstant(ZoneOffset.UTC), ZoneOffset.UTC)
        val db = testPersistence(context)
        val store = editor(db, clock(jan))
        val project = store.addProject(sid(0), "Cycle")
        val note = store.addNote(Note(NoteId(""), sid(0), "Cycle", "Notes"))
        val reminders = listOf(Reminder.At(jan.atTime(8, 0)), Reminder.Before(60))
        val parent = store.addTask(Task(tid(0), sid(0), "Close", day = jan, recurrence = Recurrence(RepeatUnit.Month),
            noteId = note.id, projectId = project.id, deadline = jan.plusDays(3), reminders = reminders, started = true))
        val child = store.addSubtask(parent.id, Task(tid(0), sid(0), "Line", day = jan.minusDays(1), reminders = reminders))!!
        val other = store.addSubtask(parent.id, Task(tid(0), sid(0), "Independent", day = jan, recurrence = Recurrence()))!!
        store.completeTree(parent.id)
        db.close()

        val again = testPersistence(context)
        val reopened = editor(again, clock(feb))
        val before = reopened.tasks.toList()
        assertEquals(3, before.size)
        val t = reopened.task(parent.id)!!
        assertEquals(feb, t.day)
        assertEquals(jan.plusDays(3), t.deadline)
        assertEquals(note.id, t.noteId)
        assertEquals(project.id, t.projectId)
        assertEquals(listOf(Reminder.Before(60)), t.reminders)
        assertEquals(feb.minusDays(1), reopened.task(child.id)!!.day)
        assertFalse(reopened.task(child.id)!!.done)
        assertEquals(jan.plusDays(1), reopened.task(other.id)!!.day)
        reopened.setDone(t.id)
        assertEquals(LocalDate.of(2027, 3, 31), reopened.task(t.id)!!.day)
        assertEquals(2, reopened.task(t.id)!!.habit.streak)
        assertEquals(1, reopened.task(other.id)!!.habit.total)
        reopened.restoreTasks(before)
        again.close()

        val restored = testPersistence(context)
        assertEquals(before, editor(restored, clock(feb)).tasks.toList())
        restored.close()
    }

    @Test fun removingTheRuleLetsTheHabitFinishPermanently() {
        val store = editor()
        val t = store.addTask(Task(tid(0), sid(0), "Read", recurrence = Recurrence()))
        assertNotNull(t.day)
        store.updateTask(t.copy(recurrence = null))
        store.setDone(t.id)
        assertTrue(store.task(t.id)!!.done)
        store.toggleTask(t.id)
        assertFalse(store.task(t.id)!!.done)
    }

    @Test fun recurrenceAndStatsSurviveDatabaseBackupAndTrash() {
        val db = testPersistence(context)
        val store = editor(db)
        val note = store.addNote(Note(NoteId(""), sid(0), "Routine", "Body"))
        val project = store.addProject(sid(0), "Routine")
        val t = store.addTask(Task(tid(0), sid(0), "Read", day = inDays(0), noteId = note.id, projectId = project.id,
            recurrence = Recurrence(RepeatUnit.Month), tags = listOf("habit"), who = ME))
        store.setDone(t.id)
        val saved = store.task(t.id)!!
        db.close()
        val reopened = editor(testPersistence(context))
        assertEquals(saved, reopened.task(t.id))
        val backup = Backup.read(Backup.write(reopened))
        assertEquals(saved, backup.tasks.single())
        val entry = reopened.deleteTask(t.id)
        val afterRestart = editor(testPersistence(context))
        assertTrue(afterRestart.restore(entry))
        assertEquals(saved, afterRestart.task(t.id))
        val older = Backup.taskJson(saved, LocalDate.now().toEpochDay()).apply { remove("recurrence"); remove("habit") }
        assertNull(Backup.taskFrom(older, LocalDate.now().toEpochDay()).recurrence)
        assertEquals(HabitProgress(), Backup.taskFrom(older, LocalDate.now().toEpochDay()).habit)
    }

    @Test fun anOldDatabaseFromV13IsUpgradedWhenItIsRead() {
        val t = me.pallino.data.legacy.LegacyTask(1, 0, "Existing", day = inDays(2))
        me.pallino.data.legacy.LegacyDatabase(context).use { it.write(me.pallino.data.legacy.LegacyContents(listOf(t), emptyList(), null)) }
        SQLiteDatabase.openDatabase(context.getDatabasePath("pallino.db").path, null, SQLiteDatabase.OPEN_READWRITE).use {
            it.execSQL("ALTER TABLE tasks DROP COLUMN recurrence")
            it.execSQL("ALTER TABLE tasks DROP COLUMN habit")
            it.version = 13
        }
        me.pallino.data.legacy.LegacyDatabase(context).use {
            assertEquals(listOf(t), it.read().tasks)
            assertEquals(14, it.readableDatabase.version)
        }
    }
}
