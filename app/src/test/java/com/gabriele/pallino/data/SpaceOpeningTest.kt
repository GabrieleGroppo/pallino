package com.gabriele.pallino.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.DayOfWeek
import java.time.LocalDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SpaceOpeningTest {
    private val now = LocalDateTime.of(2026, 11, 2, 10, 0)
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test fun taskNotificationsAlwaysWinEvenWithSchedulesDisabled() {
        val store = AppStore()
        val work = store.addSpace("Work", 0)
        val task = store.addTask(Task(tid(0), work, "A notified task"))
        store.spaceOpening = SpaceOpeningPreferences(enabled = true, rules = listOf(SpaceSchedule(space = sid(0), days = setOf(now.dayOfWeek), allDay = true)))
        assertEquals(sid(0), store.applyOpeningSpace(now = now))
        assertEquals(work, store.applyOpeningSpace(task.id, now))
        assertEquals(work, store.space)
        assertEquals(work, store.tasksSpace)
        assertEquals(work, store.notesSpace)
        store.spaceOpening = store.spaceOpening.copy(enabled = false)
        store.space = sid(0)
        assertEquals(work, store.applyOpeningSpace(task.id, now))
    }

    @Test fun automaticChoicesDoNotReinforceThemselvesButNotificationChoicesTrain() {
        val store = AppStore()
        val work = store.addSpace("Work", 0)
        val task = store.addTask(Task(tid(0), sid(0), "Personal"))
        val preferences = SpaceOpeningPreferences(enabled = true, learnHabits = true, habits = listOf(SpaceHabit(work, DayOfWeek.MONDAY, 10, 4)))
        store.spaceOpening = preferences
        assertEquals(work, store.applyOpeningSpace(now = now))
        assertEquals(preferences.habits, store.spaceOpening.habits)
        store.applyOpeningSpace(task.id, now)
        assertEquals(1, store.spaceOpening.habits.single { it.space == sid(0) }.count)
    }

    @Test fun preferencesPersistThroughRestartBackupAndSpaceReordering() {
        testPersistence(context).use { db ->
            val store = AppStore(db)
            val work = store.addSpace("Work", 0)
            store.spaceOpening = SpaceOpeningPreferences(true, true,
                listOf(SpaceSchedule(id = "work", space = work, days = setOf(now.dayOfWeek), allDay = true)),
                listOf(SpaceHabit(work, now.dayOfWeek, now.hour, 4)))
        }
        testPersistence(context).use { db ->
            val store = AppStore(db)
            assertEquals(sid(1), store.applyOpeningSpace(now = now))
            store.moveSpace(1, 0)
            assertEquals(sid(0), store.spaceOpening.rules.single().space)
            assertEquals(sid(0), store.spaceOpening.habits.single().space)
            val backup = Backup.read(Backup.write(store))
            store.eraseAll()
            assertFalse(store.spaceOpening.enabled)
            store.replaceAll(backup.tasks, backup.notes, backup.settings, backup.spaces, backup.projects, backup.places)
            assertEquals(sid(0), store.applyOpeningSpace(now = now))
            store.deleteSpace(sid(0), moveTo = sid(1))
            assertTrue(store.spaceOpening.rules.isEmpty())
            assertTrue(store.spaceOpening.habits.isEmpty())
        }
    }
}
