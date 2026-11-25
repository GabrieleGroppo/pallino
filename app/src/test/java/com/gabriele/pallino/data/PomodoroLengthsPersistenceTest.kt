package com.gabriele.pallino.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.gabriele.pallino.data.settings.PomodoroLengths
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** How long a pomodoro's focus and break last: kept on the phone and in backups; older backups get 25 and 5 minutes. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PomodoroLengthsPersistenceTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val mine = PomodoroLengths(focusMinutes = 50, breakMinutes = 10)

    @Test fun theDefaultsAreTwentyFiveAndFive() {
        assertEquals(PomodoroLengths(25, 5), editor(testPersistence(context)).pomodoro)
    }

    @Test fun theyStayAfterARestartAndComeBackWithABackup() {
        val a = editor(testPersistence(context))
        a.pomodoro = mine
        val b = editor(testPersistence(context))
        assertEquals(mine, b.pomodoro)
        val backup = Backup.read(Backup.write(b))
        b.eraseAll()
        assertEquals(PomodoroLengths(), b.pomodoro)
        b.replaceAll(backup.tasks, backup.notes, backup.settings, backup.spaces, backup.projects, backup.places)
        assertEquals(mine, b.pomodoro)
    }

    @Test fun aBackupWithoutThemOrWithSomethingUnreadableGivesTheDefaults() {
        val a = editor(testPersistence(context))
        a.pomodoro = mine
        // as one written before they were a setting
        val older = Backup.read(Backup.write(a))
        a.replaceAll(older.tasks, older.notes, older.settings!! - "pomodoro", older.spaces, older.projects, older.places)
        assertEquals(PomodoroLengths(), a.pomodoro)
        listOf(null, "", "25", "25 5 5", "0 5", "25 0", "200 5", "25 61", "a b").forEach { assertEquals(it, PomodoroLengths(), PomodoroLengths.read(it)) }
        assertEquals(mine, PomodoroLengths.read(mine.encode()))
    }

    @Test fun theStepsStayWithinTheRange() {
        assertEquals(PomodoroLengths(30, 5), PomodoroLengths().focusBy(1))
        assertEquals(PomodoroLengths(5, 5), PomodoroLengths(5, 5).focusBy(-1))
        assertEquals(PomodoroLengths(180, 5), PomodoroLengths(180, 5).focusBy(1))
        assertEquals(PomodoroLengths(25, 6), PomodoroLengths().breakBy(1))
        assertEquals(PomodoroLengths(25, 1), PomodoroLengths(25, 1).breakBy(-1))
        assertEquals(PomodoroLengths(25, 60), PomodoroLengths(25, 60).breakBy(1))
    }
}
