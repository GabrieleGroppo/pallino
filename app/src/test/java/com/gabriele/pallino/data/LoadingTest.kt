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
        var saves = 0
        var taskReads = 0
        var noteReads = 0

        override fun getSetting(key: String) = p.getSetting(key).also { settingReads++ }
        override fun allSettings() = p.allSettings().also { allSettingsReads++ }
        override fun loadTrash() = trash.also { trashReads++ }
        override fun loadTasks() = p.loadTasks().also { taskReads++ }
        override fun loadNotes() = p.loadNotes().also { noteReads++ }
        override fun saveTrash(trash: List<Trashed>) { this.trash = trash }
        override fun saveTasks(tasks: List<Task>) = p.saveTasks(tasks).also { saves++ }
        override fun saveNotes(notes: List<Note>) = p.saveNotes(notes).also { saves++ }
        override fun saveSpaces(spaces: List<Space>) = p.saveSpaces(spaces).also { saves++ }
        override fun saveProjects(projects: List<Project>) = p.saveProjects(projects).also { saves++ }
        override fun savePlaces(places: List<Place>) = p.savePlaces(places).also { saves++ }
    }

    /** The sample data saved in [p], and the counts started again: what the next load reads. */
    private fun saved(p: Counting = Counting()) = p.apply {
        demoStore(this)
        settingReads = 0
        allSettingsReads = 0
        trashReads = 0
        saves = 0
        taskReads = 0
        noteReads = 0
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

    @Test
    fun whatOlderVersionsLeftIsFixedAsTheAppStartsNotAtEveryLoad() {
        val old = demoTasks().map { if (it.id == tid(16)) it.copy(parentId = tid(15)) else it }
        val p = Counting(MemoryPersistence(old, demoNotes(), demoSpaces() + Space("personal", 2), demoProjects(), demoPlaces()))
        val loaded = editor(p)
        assertEquals(0, p.saves)
        assertEquals(tid(15), loaded.task(tid(16))!!.parentId)
        started(p)
        val s = editor(p)
        assertEquals(tid(2), s.task(tid(16))!!.parentId)
        assertEquals("personal 2", s.spaces.last().name)
        // and once fixed, starting again changes nothing
        p.saves = 0
        started(p)
        assertEquals(0, p.saves)
    }

    @Test
    fun whatTouchesOnlyTheSpacesOrThePreferencesDoesNotReadTheTasksAndTheNotes() {
        val p = saved()
        val s = editor(p)
        assertEquals(demoSpaces().map { it.name }, s.spaces.map { it.name })
        assertEquals(demoProjects(), s.projects)
        editor(p).firstName = "Ada"
        editor(p).addPerson(sid(0), "Bruno")
        assertEquals(0, p.taskReads)
        assertEquals(0, p.noteReads)
        editor(p).toggleTask(tid(1))
        assertEquals(1, p.taskReads)
    }

    @Test
    fun aNewStartIsToldFromDataWithNoSpacesSaved() {
        assertEquals(listOf("Personal"), started(MemoryPersistence()).spaces.map { it.name })
        // tasks from before 0.10, when the three spaces were fixed
        val old = MemoryPersistence(tasks = listOf(Task(tid(1), SpaceId("x"), "Old")))
        assertEquals(listOf("University", "Personal", "Rotaract"), started(old).spaces.take(3).map { it.name })
        assertEquals(emptyList<Note>(), old.notes) // saved as empty, so the next start isn't a new one
    }
}
