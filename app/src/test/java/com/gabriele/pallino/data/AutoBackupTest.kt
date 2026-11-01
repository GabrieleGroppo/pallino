package com.gabriele.pallino.data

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
import com.gabriele.pallino.data.settings.store.StoreSettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AutoBackupTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val today = LocalDate.of(2026, 10, 27)

    private fun store() = demoStore().apply { completeOnboarding("Gabriele", "Groppo") }

    /** Today's backup of [s], as the activity asks for it. */
    private fun due(s: AppStore, day: LocalDate): AutoBackup.Pending? = runBlocking {
        val settings = StoreSettingsRepository(s, Dispatchers.Unconfined).observeSettings().first()
        AutoBackup.due(context, settings, s.hasOwnData, day) { Backup.write(s) }
    }

    @Before
    fun clean() = AutoBackup.deleteAll(context)

    @Test
    fun onceADayWithEverything() {
        val s = store()
        val p = due(s, today)!!
        AutoBackup.write(context, p)
        assertNull(due(s, today)) // already made today
        val b = Backup.read(AutoBackup.list(context).single().readText())
        assertEquals(s.tasks.size, b.tasks.size)
        assertEquals(s.notes.size, b.notes.size)
        assertEquals("Gabriele", b.settings!!["user_first"])
        assertEquals(today, AutoBackup.dateOf(AutoBackup.list(context).single()))
        assertNotNull(due(s, today.plusDays(1)))
    }

    @Test
    fun theLastSevenStay() {
        val s = store()
        (0L until 9L).forEach { AutoBackup.write(context, due(s, today.plusDays(it))!!) }
        assertEquals((8L downTo 2L).map { today.plusDays(it) }, AutoBackup.list(context).map { AutoBackup.dateOf(it) })
    }

    @Test
    fun offOrNothingToSave() {
        val s = store()
        s.autoBackup = false
        assertNull(due(s, today))
        // an empty phone (a new start, after Erase data) doesn't push good backups out
        assertNull(due(AppStore().apply { completeOnboarding("G", "G") }, today))
        assertNull(due(demoStore(), today)) // no user yet
    }
}
