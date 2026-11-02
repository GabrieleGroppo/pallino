package com.gabriele.pallino.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.gabriele.pallino.data.settings.DayPart
import com.gabriele.pallino.data.settings.DayParts
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalTime

/** The times of morning, afternoon and evening: kept on the phone and in backups; older backups get the defaults. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DayPartsPersistenceTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val mine = DayParts(LocalTime.of(8, 30), LocalTime.of(15, 0), LocalTime.of(20, 45))

    @Test fun theDefaultsAreTenFourAndNine() {
        val parts = editor(testPersistence(context)).dayParts
        assertEquals(listOf(LocalTime.of(10, 0), LocalTime.of(16, 0), LocalTime.of(21, 0)), DayPart.entries.map(parts::at))
    }

    @Test fun theyStayAfterARestartAndComeBackWithABackup() {
        val a = editor(testPersistence(context))
        a.dayParts = mine
        val b = editor(testPersistence(context))
        assertEquals(mine, b.dayParts)
        val backup = Backup.read(Backup.write(b))
        b.eraseAll()
        assertEquals(DayParts(), b.dayParts)
        b.replaceAll(backup.tasks, backup.notes, backup.settings, backup.spaces, backup.projects, backup.places)
        assertEquals(mine, b.dayParts)
    }

    @Test fun aBackupWithoutThemOrWithSomethingUnreadableGivesTheDefaults() {
        val a = editor(testPersistence(context))
        a.dayParts = mine
        // as one written before they were a setting
        val older = Backup.read(Backup.write(a))
        a.replaceAll(older.tasks, older.notes, older.settings!! - "dayParts", older.spaces, older.projects, older.places)
        assertEquals(DayParts(), a.dayParts)
        listOf(null, "", "10:00 16:00", "10:00 16:00 25:00", "morning").forEach { assertEquals(it, DayParts(), DayParts.read(it)) }
        assertEquals(mine, DayParts.read(mine.encode()))
    }
}
