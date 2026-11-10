package com.gabriele.pallino.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

/** What loading the data for one change or one screen reads: only what that change or screen needs. */
class LoadingTest {
    /** [MemoryPersistence] counting what is read from it. */
    private class Counting(private val p: MemoryPersistence = MemoryPersistence()) : Persistence by p {
        var settingReads = 0
        var allSettingsReads = 0
        var trashReads = 0
        var trash: List<Trashed> = emptyList()

        override fun getSetting(key: String) = p.getSetting(key).also { settingReads++ }
        override fun allSettings() = p.allSettings().also { allSettingsReads++ }
        override fun loadTrash() = trash.also { trashReads++ }
        override fun saveTrash(trash: List<Trashed>) { this.trash = trash }
    }

    /** The sample data saved in [p], and the counts started again: what the next load reads. */
    private fun saved(p: Counting = Counting()) = p.apply {
        demoStore(this)
        settingReads = 0
        allSettingsReads = 0
        trashReads = 0
    }

    @Test
    fun thePreferencesAreReadInOneGo() {
        val p = saved()
        p.setSetting("user_first", "Ada")
        p.setSetting("theme", "dark")
        p.setSetting("profileName", "Ada Lovelace")
        val s = editor(p)
        assertEquals(0, p.settingReads)
        assertEquals(1, p.allSettingsReads)
        assertEquals("Ada", s.firstName)
        assertEquals(ThemeMode.Dark, s.theme)
        assertEquals("Ada Lovelace", s.legacyName)
    }

    @Test
    fun theTrashIsReadOnlyByWhatTouchesIt() {
        val p = saved()
        editor(p).toggleTask(tid(1))
        editor(p).addNote(Note(NoteId(""), sid(0), "New", "text"))
        assertEquals(0, p.trashReads)
        val id = editor(p).deleteTask(tid(3))
        assertEquals(1, p.trashReads)
        val s = editor(p)
        assertEquals(listOf(id), s.trash.map { it.id })
        assertTrue(s.restore(id))
        assertEquals(2, p.trashReads)
    }

    @Test
    fun whatIsTooOldInTheTrashIsNotShownAndGoesAsTheAppStarts() {
        val p = saved()
        val id = editor(p).deleteTask(tid(3))!!
        p.trash = p.trash.map { it.copy(at = LocalDateTime.now().minusDays(TRASH_DAYS + 1)) }
        assertTrue(editor(p).trash.isEmpty())
        assertEquals(listOf(id), p.trash.map { it.id })
        editor(p).startUp()
        assertTrue(p.trash.isEmpty())
    }
}
