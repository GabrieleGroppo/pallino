package com.gabriele.taskapp.data

import com.gabriele.taskapp.logic.rank
import com.gabriele.taskapp.logic.spaceGuide
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpaceTest {
    @Test
    fun projectsBelongToOneSpace() {
        val s = AppStore()
        val t = s.task(7)!! // University, Thesis
        s.updateTask(t.copy(space = 1))
        assertNull(s.task(7)!!.projectId) // moved to Personal: no longer in Thesis
        val n = s.note(NOTE_THESIS)!!
        s.updateNote(n.copy(space = 2))
        assertNull(s.note(NOTE_THESIS)!!.projectId)
        // a task can't be put in another space's project
        val added = s.addTask(Task(0, 1, "Wrong", day = 0, projectId = PROJECT_THESIS))
        assertNull(added.projectId)
    }

    @Test
    fun deletingAProjectKeepsItsTasksAndNotes() {
        val s = AppStore()
        val tasks = s.tasks.count { it.projectId == PROJECT_DINNER }
        s.deleteProject(PROJECT_DINNER)
        assertNull(s.project(PROJECT_DINNER))
        assertTrue(s.tasks.none { it.projectId == PROJECT_DINNER })
        assertEquals(demoTasks().size, s.tasks.size)
        assertTrue(tasks > 0)
        assertTrue(s.notes.none { it.projectId == PROJECT_DINNER })
    }

    @Test
    fun deletingASpaceMovesOrDeletesWhatIsInIt() {
        val s = AppStore()
        val personal = s.tasks.filter { it.space == 1 }.map { it.id }
        assertTrue(s.deleteSpace(1, moveTo = 2)) // Personal → Rotaract
        assertEquals(listOf("University", "Rotaract"), Spaces.map { it.name })
        assertTrue(personal.all { s.task(it)!!.space == 1 }) // Rotaract is now at 1
        assertEquals(1, s.project(PROJECT_PAPERWORK)!!.space)

        val t = AppStore()
        val gone = t.tasks.filter { it.space == 2 }.map { it.id }
        assertTrue(t.deleteSpace(2))
        assertTrue(gone.none { t.task(it) != null })
        assertTrue(t.notes.none { it.space == 2 })
        assertNull(t.project(PROJECT_DINNER))
        assertFalse(AppStore().also { a -> while (Spaces.size > 1) a.deleteSpace(0) }.deleteSpace(0)) // one is always left
    }

    @Test
    fun reorderingSpacesKeepsEverythingInItsSpace() {
        val s = AppStore()
        val rotaract = s.tasks.filter { it.space == 2 }.map { it.id }
        val university = s.tasks.filter { it.space == 0 }.map { it.id }
        s.space = 2
        s.moveSpace(2, 0) // Rotaract first
        assertEquals(listOf("Rotaract", "University", "Personal"), Spaces.map { it.name })
        assertTrue(rotaract.all { s.task(it)!!.space == 0 })
        assertTrue(university.all { s.task(it)!!.space == 1 })
        assertEquals(0, s.project(PROJECT_DINNER)!!.space)
        assertEquals(1, s.note(NOTE_THESIS)!!.space)
        assertEquals(0, s.space) // still on Rotaract
        assertEquals("Rotaract prompt: charity first", rankAllFirstReason(s, 2))
    }

    private fun rankAllFirstReason(s: AppStore, taskId: Int) =
        com.gabriele.taskapp.logic.rank(s.task(taskId)!!, s.focusContext()).reasons.first { "prompt" in it }

    @Test
    fun notesTakeTheirProjectFromAmpersand() {
        val s = AppStore()
        val n = s.addNote(Note("", 0, "Reading list &thesis", "Papers to read\n&new-one"))
        assertEquals(PROJECT_THESIS, n.projectId) // the first & wins
        assertEquals("Reading list", n.title)
        assertFalse("&" in n.body)
        val m = s.addNote(Note("", 0, "Lab", "Plan &Lab-work"))
        assertEquals("Lab work", s.project(m.projectId)!!.name)
    }

    @Test
    fun onlyEmptySpacesCanBeDeletedAndTheRestMoveDown() {
        val s = AppStore()
        val work = s.addSpace("Work", 3)
        val hobby = s.addSpace("Hobby", 4)
        s.addProject(work, "Clients")
        val guitar = s.addProject(hobby, "Guitar")
        val t = s.addTask(Task(0, hobby, "Restring the guitar", day = 2, projectId = guitar.id))
        s.space = hobby

        assertTrue(s.deleteSpace(work)) // empty but for a project
        assertEquals(listOf("University", "Personal", "Rotaract", "Hobby"), Spaces.map { it.name })
        assertEquals(3, s.task(t.id)!!.space)
        assertEquals(3, s.project(guitar.id)!!.space)
        assertEquals(guitar.id, s.task(t.id)!!.projectId)
        assertTrue(s.projects.none { it.name == "Clients" })
        assertEquals(3, s.space)
    }

    @Test
    fun thePromptSaysWhatComesFirstAndWhatCanWait() {
        val g = spaceGuide("The thesis comes first. Exams matter in the weeks before them. Reading groups can wait.")
        assertEquals(listOf("thesis", "exams"), g.focus.values.toList())
        assertEquals(listOf("reading", "groups"), g.later.values.toList())
        val it = spaceGuide("La tesi viene prima. Le riunioni possono aspettare.")
        assertEquals(listOf("tesi"), it.focus.values.toList())
        assertEquals(listOf("riunioni"), it.later.values.toList())
    }

    @Test
    fun focusRanksWithThePrompt() {
        val s = AppStore()
        val ctx = s.focusContext()
        val slides = s.task(17)!! // "Prepare slides for the reading group"
        val thesis = s.task(7)!! // in the Thesis project
        assertTrue(rank(slides, ctx).score < rank(slides).score)
        assertTrue(rank(slides, ctx).reasons.any { "can wait" in it })
        assertTrue(rank(thesis, ctx).score > rank(thesis).score)
        assertEquals("University prompt: thesis first", rank(thesis, ctx).reasons.last())
        // no prompt, no change
        s.updateSpace(0, Spaces[0].copy(prompt = ""))
        assertEquals(rank(thesis).score, rank(thesis, s.focusContext()).score)
    }
}
