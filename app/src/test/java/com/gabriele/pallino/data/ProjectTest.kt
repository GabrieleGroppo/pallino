package com.gabriele.pallino.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProjectTest {
    @Test
    fun aSpaceHasOneProjectByEachName() {
        val s = demoStore()
        val before = s.projects.size
        // "Thesis" in University, written in other ways: the same project, not a new one
        listOf("Thesis", " thesis ", "THESIS!").forEach { assertEquals(PROJECT_THESIS, s.addProject(sid(0), it).id) }
        assertEquals(before, s.projects.size)
        assertTrue(s.projectNameTaken(sid(0), "thesis"))
        assertFalse(s.projectNameTaken(sid(0), "Thesis", except = PROJECT_THESIS)) // its own name
        assertEquals(PROJECT_DINNER, s.addProject(sid(2), "charity-dinner").id) // as & reads it
        assertEquals(PROJECT_DINNER, s.resolveProject(sid(2), "CharityDinner").id)
        // another space can have one with the same name
        val other = s.addProject(sid(1), "Thesis")
        assertEquals(sid(1), other.space)
        assertEquals(before + 1, s.projects.size)
        assertTrue(sameProjectName("Charity dinner", "charity  DINNER"))
        assertFalse(sameProjectName("Thesis", "Theses"))
        assertTrue(sameProjectName("🎉", " 🎉 ")) // only symbols: compared as written
        assertFalse(sameProjectName("🎉", "🎸"))
    }

    @Test
    fun renamingToANameInUseIsRefused() {
        val s = demoStore()
        assertFalse(s.renameProject(PROJECT_EXAMS, "thesis"))
        assertEquals("Exams", s.project(PROJECT_EXAMS)!!.name)
        assertFalse(s.renameProject(PROJECT_EXAMS, "  "))
        assertTrue(s.renameProject(PROJECT_EXAMS, "exams")) // its own name, in another case
        assertEquals("exams", s.project(PROJECT_EXAMS)!!.name)
        assertTrue(s.renameProject(PROJECT_EXAMS, "Paperwork")) // a project of another space
        assertEquals("Paperwork", s.project(PROJECT_EXAMS)!!.name)
    }

    @Test
    fun projectsWithTheSameNameFromBeforeBecomeOne() {
        val twin = ProjectId("0b6e3d52-8c1f-4a7e-a2d9-5f4c3b2a1eff")
        val p = MemoryPersistence(
            tasks = listOf(Task(tid(1), sid(0), "Write the abstract", projectId = PROJECT_THESIS), Task(tid(2), sid(0), "Read the papers", projectId = twin)),
            notes = listOf(Note(NoteId("n1"), sid(0), "Sources", "", projectId = twin)),
            spaces = demoSpaces(),
            projects = listOf(Project(PROJECT_THESIS, sid(0), "Thesis"), Project(twin, sid(0), "thesis "), Project(ProjectId("p3"), sid(1), "Thesis")),
        )
        val s = AppStore(p)
        assertEquals(listOf(PROJECT_THESIS, ProjectId("p3")), s.projects.map { it.id }) // the one in Personal is another project
        assertEquals(PROJECT_THESIS, s.task(tid(2))!!.projectId)
        assertEquals(PROJECT_THESIS, s.note(NoteId("n1"))!!.projectId)
        // and saved so
        assertEquals(listOf(PROJECT_THESIS, ProjectId("p3")), p.projects!!.map { it.id })
        assertTrue(p.tasks!!.all { it.projectId == PROJECT_THESIS })
    }

    @Test
    fun movingASpaceIntoAnotherJoinsTheirProjects() {
        val s = demoStore()
        val work = s.addSpace("Work", 3)
        val paperwork = s.addProject(work, "Paperwork")
        val t = s.addTask(Task(tid(0), work, "Expense report", projectId = paperwork.id))
        val n = s.addNote(Note(NoteId(""), work, "Receipts", "", projectId = paperwork.id))
        val invoices = s.addProject(work, "Invoices")
        assertTrue(s.deleteSpace(work, moveTo = sid(1))) // into Personal, which has a Paperwork
        assertEquals(1, s.projects.count { it.space == sid(1) && it.name == "Paperwork" })
        assertEquals(PROJECT_PAPERWORK, s.task(t.id)!!.projectId)
        assertEquals(PROJECT_PAPERWORK, s.note(n.id)!!.projectId)
        assertEquals(sid(1), s.project(invoices.id)!!.space) // a new name just moves
    }

    @Test
    fun aProjectBackFromTheTrashJoinsOneMadeSinceWithItsName() {
        val s = demoStore()
        val tasks = s.tasks.filter { it.projectId == PROJECT_DINNER }.map { it.id }
        val entry = s.deleteProject(PROJECT_DINNER)
        val again = s.addProject(sid(2), "Charity Dinner")
        val t = s.addTask(Task(tid(0), sid(2), "Print the menus", projectId = again.id))
        assertTrue(s.restore(entry))
        assertEquals(1, s.projects.count { it.space == sid(2) && sameProjectName(it.name, "Charity dinner") })
        assertNull(s.project(PROJECT_DINNER))
        assertTrue(tasks.all { s.task(it)!!.projectId == again.id })
        assertEquals(again.id, s.task(t.id)!!.projectId)
        assertTrue(s.notes.filter { it.space == sid(2) }.all { it.projectId == again.id })
        assertNotNull(s.project(again.id))
    }

    @Test
    fun importingNotesUsesTheProjectThatIsThere() {
        val s = demoStore()
        val before = s.projects.size
        s.importNotes(listOf(ImportedNote("Menu", emptyList(), emptyList(), "Risotto", project = "charity dinner")), sid(2))
        assertEquals(before, s.projects.size)
        assertEquals(PROJECT_DINNER, s.notes.first { it.title == "Menu" }.projectId)
    }
}
