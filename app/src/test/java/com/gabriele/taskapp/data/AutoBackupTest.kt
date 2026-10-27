package com.gabriele.taskapp.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AutoBackupTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val today = LocalDate.of(2026, 10, 27)

    private fun store() = demoStore().apply { completeOnboarding("Gabriele", "Groppo") }

    @Before
    fun clean() = AutoBackup.deleteAll(context)

    @Test
    fun onceADayWithEverything() {
        val s = store()
        val p = AutoBackup.due(context, s, today)!!
        AutoBackup.write(context, p)
        assertNull(AutoBackup.due(context, s, today)) // already made today
        val b = Backup.read(AutoBackup.list(context).single().readText())
        assertEquals(s.tasks.size, b.tasks.size)
        assertEquals(s.notes.size, b.notes.size)
        assertEquals("Gabriele", b.settings!!["user_first"])
        assertEquals(today, AutoBackup.dateOf(AutoBackup.list(context).single()))
        assertNotNull(AutoBackup.due(context, s, today.plusDays(1)))
    }

    @Test
    fun theLastSevenStay() {
        val s = store()
        (0L until 9L).forEach { AutoBackup.write(context, AutoBackup.due(context, s, today.plusDays(it))!!) }
        assertEquals((8L downTo 2L).map { today.plusDays(it) }, AutoBackup.list(context).map { AutoBackup.dateOf(it) })
    }

    @Test
    fun offOrNothingToSave() {
        val s = store()
        s.autoBackup = false
        assertNull(AutoBackup.due(context, s, today))
        // an empty phone (a new start, after Erase data) doesn't push good backups out
        assertNull(AutoBackup.due(context, AppStore().apply { completeOnboarding("G", "G") }, today))
        assertNull(AutoBackup.due(context, demoStore(), today)) // no user yet
    }
}
