package com.gabriele.pallino.data

import com.gabriele.pallino.logic.rankAll
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtaskTest {
    private fun store() = demoStore()

    @Test
    fun subtasksInheritTagsAndProjectOnly() {
        val s = store()
        val parent = s.task(2)!! // Rotaract, Charity dinner, !!!, today 6 PM, #dinner, assigned to Luca, linked to a note
        val sub = s.addSubtask(2, Task(0, 0, "Print the menus", day = inDays(3), tags = listOf("print")))!!
        assertEquals(2, sub.parentId)
        assertEquals(listOf("dinner", "print"), sub.tags)
        assertEquals(parent.space, sub.space)
        assertEquals(PROJECT_DINNER, sub.projectId)
        assertEquals(4, sub.prio)
        assertEquals(inDays(3), sub.day)
        assertEquals("", sub.who)
        assertNull(sub.noteId)
    }

    @Test
    fun twoLevelsOnly() {
        val s = store()
        // demo: 2 → 14, 15, 16
        assertEquals(listOf(14, 15, 16), s.children(2).map { it.id })
        assertEquals(listOf(2), s.ancestors(16).map { it.id })
        assertEquals(0 to 3, s.progress(2))
        s.toggleTask(16)
        assertEquals(1 to 3, s.progress(2))
        // a subtask can't have subtasks
        assertFalse(s.canHaveSubtasks(16))
        assertNull(s.addSubtask(16, Task(0, 0, "Too deep", day = inDays(0))))
        assertTrue(s.children(16).isEmpty())
    }

    @Test
    fun deeperTreesFromOldDataAreFlattened() {
        val old = demoTasks().map { if (it.id == 16) it.copy(parentId = 15) else it }
        val s = AppStore(MemoryPersistence(tasks = old))
        assertEquals(2, s.task(16)!!.parentId)
        assertTrue(s.tasks.all { t -> t.parentId == null || s.task(t.parentId)?.parentId == null })
    }

    @Test
    fun subtasksAreMadeByAssociation() {
        val s = store()
        val call = s.task(3)!! // Personal, "Call the dentist"
        val passport = s.task(6)!! // Personal, Paperwork, #admin
        assertTrue(s.parentCandidates(call.id).any { it.id == passport.id })
        assertTrue(s.setParent(call.id, passport.id))
        assertEquals(passport.id, s.task(call.id)!!.parentId)
        assertEquals(listOf("admin"), s.task(call.id)!!.tags) // takes the parent's tags
        // two levels only: no subtask under a subtask, no parent for a task that has subtasks
        val gift = s.task(8)!!
        assertFalse(s.setParent(gift.id, call.id))
        assertFalse(s.setParent(passport.id, gift.id))
        assertTrue(s.parentCandidates(passport.id).isEmpty())
        assertFalse(s.subtaskCandidates(passport.id).any { it.id == passport.id })
        // and back to a task of its own
        assertTrue(s.setParent(call.id, null))
        assertNull(s.task(call.id)!!.parentId)
    }

    @Test
    fun aSubtaskTakesItsParentsProject() {
        val s = store()
        // Personal: "Call the dentist" (no project) under "Renew passport" (Paperwork)
        assertTrue(s.setParent(3, 6))
        assertEquals(PROJECT_PAPERWORK, s.task(3)!!.projectId)
        // a parent with no project leaves the subtask's own
        val form = s.addTask(Task(0, 1, "Fill in the form", projectId = PROJECT_PAPERWORK))
        assertTrue(s.setParent(form.id, 8)) // "Buy a birthday gift for Marta", no project
        assertEquals(PROJECT_PAPERWORK, s.task(form.id)!!.projectId)
        // made top-level again, it keeps it
        assertTrue(s.setParent(3, null))
        assertEquals(PROJECT_PAPERWORK, s.task(3)!!.projectId)
    }

    @Test
    fun subtasksFollowTheirParentToAnotherProject() {
        val s = store()
        // Algorithms midterm (4, Exams) → 11, 12, 13 (Exams); 13 is put in Thesis on its own
        s.updateTask(s.task(13)!!.copy(projectId = PROJECT_THESIS))
        s.updateTask(s.task(4)!!.copy(projectId = PROJECT_THESIS, title = "Study for the midterm"))
        assertEquals(listOf(PROJECT_THESIS, PROJECT_THESIS), listOf(11, 12).map { s.task(it)!!.projectId })
        s.updateTask(s.task(13)!!.copy(projectId = null))
        s.updateTask(s.task(4)!!.copy(projectId = PROJECT_EXAMS))
        assertEquals(listOf(PROJECT_EXAMS, PROJECT_EXAMS, null), listOf(11, 12, 13).map { s.task(it)!!.projectId })
        // without a project, the ones that were in it lose it too
        s.updateTask(s.task(4)!!.copy(projectId = null))
        assertEquals(listOf(null, null, null), listOf(11, 12, 13).map { s.task(it)!!.projectId })
        // a parent moved to another space leaves the subtasks where they are
        s.updateTask(s.task(4)!!.copy(projectId = PROJECT_THESIS))
        s.updateTask(s.task(4)!!.copy(space = 1))
        assertNull(s.task(4)!!.projectId)
        assertEquals(PROJECT_THESIS, s.task(11)!!.projectId)
    }

    @Test
    fun completeAndDeleteTrees() {
        val s = store()
        s.completeTree(2)
        assertTrue(listOf(2, 14, 15, 16).all { s.task(it)!!.done })

        s.deleteKeepingSubtasks(4)
        assertNull(s.task(4))
        assertNull(s.task(11)!!.parentId) // now top-level

        s.deleteTree(2)
        assertNull(s.task(2))
        assertNull(s.task(14))
        assertNull(s.task(16))
    }

    @Test
    fun loopsInTheDataDontHang() {
        val s = store()
        s.updateTask(s.task(2)!!.copy(parentId = 16)) // 2 → 16 → 2
        assertTrue(s.descendants(2).size <= 3)
        assertTrue(s.ancestors(16).size <= 2)
    }

    @Test
    fun focusShowsTheStepsNotTheContainer() {
        val s = store()
        val ranked = rankAll(s.tasks)
        // 2 and 4 have open subtasks: their subtasks are listed instead, close to the parent's importance
        assertFalse(ranked.any { it.task.id == 2 || it.task.id == 4 })
        val step = ranked.first { it.task.id == 14 }
        assertEquals("Part of “Finalize charity dinner menu”", step.reasons.first())
        assertTrue(step.score >= 55)
        // once all its subtasks are done, the parent comes back
        listOf(14, 15, 16).forEach(s::toggleTask)
        assertTrue(rankAll(s.tasks).any { it.task.id == 2 })
    }
}

/** Persistence in memory, to start a store from given data. */
class MemoryPersistence(
    var tasks: List<Task>? = null,
    var notes: List<Note>? = null,
    var spaces: List<Space>? = null,
    var projects: List<Project>? = null,
    var places: List<Place>? = null,
) : Persistence {
    private val settings = mutableMapOf<String, String>()
    override fun loadTasks() = tasks
    override fun loadNotes() = notes
    override fun saveTasks(tasks: List<Task>) { this.tasks = tasks }
    override fun saveNotes(notes: List<Note>) { this.notes = notes }
    override fun getSetting(key: String) = settings[key]
    override fun setSetting(key: String, value: String) { settings[key] = value }
    override fun allSettings() = settings.toMap()
    override fun clearSettings() = settings.clear()
    override fun loadSpaces() = spaces
    override fun saveSpaces(spaces: List<Space>) { this.spaces = spaces }
    override fun loadProjects() = projects
    override fun saveProjects(projects: List<Project>) { this.projects = projects }
    override fun loadPlaces() = places
    override fun savePlaces(places: List<Place>) { this.places = places }
}
