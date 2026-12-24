package me.pallino.data

import me.pallino.data.spaces.withDistinctPalettes
import me.pallino.logic.focusContextOf
import me.pallino.logic.rank
import me.pallino.logic.spaceGuide
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpaceTest {
    @Test fun creatingOrEditingASpaceCannotTakeAnotherColour() {
        val s = demoStore()
        val taken = s.spaces.first().palette
        val fourth = s.addSpace("Office", taken)
        val office = s.spaces.single { it.id == fourth }
        assertTrue(office.palette != taken)
        s.updateSpace(fourth, office.copy(palette = taken, name = "Work"))
        assertEquals(office.copy(name = "Work"), s.spaces.single { it.id == fourth })
        assertEquals(s.spaces.size, s.spaces.map { it.palette }.distinct().size)
    }

    @Test fun sharedColoursAreResolvedLocallyAndRemainStableWhenMoved() {
        val original = List(12) { Space("Space $it", if (it == 2) 5 else 1) }
        val visible = original.withDistinctPalettes()
        assertEquals(5, visible[2].palette)
        assertEquals(original.size, visible.map { it.palette }.toSet().size)
        assertEquals(visible.reversed(), original.reversed().withDistinctPalettes())
        assertEquals(2, original.map { it.palette }.distinct().size)
    }

    @Test
    fun projectsBelongToOneSpace() {
        val s = demoStore()
        val t = s.task(tid(7))!! // University, Thesis
        s.updateTask(t.copy(space = sid(1)))
        assertNull(s.task(tid(7))!!.projectId) // moved to Personal: no longer in Thesis
        val n = s.note(NOTE_THESIS)!!
        s.updateNote(n.copy(space = sid(2)))
        assertNull(s.note(NOTE_THESIS)!!.projectId)
        // a task can't be put in another space's project
        val added = s.addTask(Task(tid(0), sid(1), "Wrong", day = inDays(0), projectId = PROJECT_THESIS))
        assertNull(added.projectId)
    }

    @Test
    fun deletingAProjectKeepsItsTasksAndNotes() {
        val s = demoStore()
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
        val s = demoStore()
        val personal = s.tasks.filter { it.space == sid(1) }.map { it.id }
        assertTrue(s.deleteSpace(sid(1), moveTo = sid(2))) // Personal → Rotaract
        assertEquals(listOf("University", "Rotaract"), Spaces.map { it.name })
        assertTrue(personal.all { s.task(it)!!.space == sid(1) }) // Rotaract is now at 1
        assertEquals(sid(1), s.project(PROJECT_PAPERWORK)!!.space)

        val t = demoStore()
        val gone = t.tasks.filter { it.space == sid(2) }.map { it.id }
        assertTrue(t.deleteSpace(sid(2)))
        assertTrue(gone.none { t.task(it) != null })
        assertTrue(t.notes.none { it.space == sid(2) })
        assertNull(t.project(PROJECT_DINNER))
        assertFalse(demoStore().also { a -> while (Spaces.size > 1) a.deleteSpace(sid(0)) }.deleteSpace(sid(0))) // one is always left
    }

    @Test
    fun reorderingSpacesKeepsEverythingInItsSpace() {
        val s = demoStore()
        val rotaract = s.tasks.filter { it.space == sid(2) }.map { it.id }
        val university = s.tasks.filter { it.space == sid(0) }.map { it.id }
        s.space = sid(2)
        s.moveSpace(2, 0) // Rotaract first
        assertEquals(listOf("Rotaract", "University", "Personal"), Spaces.map { it.name })
        assertTrue(rotaract.all { s.task(it)!!.space == sid(0) })
        assertTrue(university.all { s.task(it)!!.space == sid(1) })
        assertEquals(sid(0), s.project(PROJECT_DINNER)!!.space)
        assertEquals(sid(1), s.note(NOTE_THESIS)!!.space)
        assertEquals(sid(0), s.space) // still on Rotaract
        assertEquals("Rotaract prompt: charity first", rankAllFirstReason(s, tid(2)))
    }

    private fun rankAllFirstReason(s: DataEditor, taskId: TaskId) =
        me.pallino.logic.rank(s.task(taskId)!!, focusContextOf(s.spaces, s.projects)).reasons.first { "prompt" in it }

    @Test
    fun notesTakeTheirProjectFromAmpersand() {
        val s = demoStore()
        val n = s.addNote(Note(NoteId(""), sid(0), "Reading list &thesis", "Papers to read\n&new-one"))
        assertEquals(PROJECT_THESIS, n.projectId) // the first & wins
        assertEquals("Reading list", n.title)
        assertFalse("&" in n.body)
        val m = s.addNote(Note(NoteId(""), sid(0), "Lab", "Plan &Lab-work"))
        assertEquals("Lab work", s.project(m.projectId)!!.name)
    }

    @Test
    fun onlyEmptySpacesCanBeDeletedAndTheRestMoveDown() {
        val s = demoStore()
        val work = s.addSpace("Work", 3)
        val hobby = s.addSpace("Hobby", 4)
        s.addProject(work, "Clients")
        val guitar = s.addProject(hobby, "Guitar")
        val t = s.addTask(Task(tid(0), hobby, "Restring the guitar", day = inDays(2), projectId = guitar.id))
        s.space = hobby

        assertTrue(s.deleteSpace(work)) // empty but for a project
        assertEquals(listOf("University", "Personal", "Rotaract", "Hobby"), Spaces.map { it.name })
        assertEquals(sid(3), s.task(t.id)!!.space)
        assertEquals(sid(3), s.project(guitar.id)!!.space)
        assertEquals(guitar.id, s.task(t.id)!!.projectId)
        assertTrue(s.projects.none { it.name == "Clients" })
        assertEquals(sid(3), s.space)
    }

    @Test
    fun aBackupFromBeforeSpacesGetsTheThreeOfThen() {
        val s = demoStore()
        // a backup of version 1: tasks by number, spaces by position, no spaces of its own
        val old = me.pallino.data.legacy.LegacyMapper.map(
            me.pallino.data.legacy.LegacyContents(listOf(me.pallino.data.legacy.LegacyTask(1, 2, "Book the venue")), emptyList(), null),
        )
        s.replaceAll(old.tasks, old.notes, emptyMap(), old.spaces)
        assertEquals(legacySpaces().map { it.name to it.palette }, Spaces.map { it.name to it.palette })
        assertEquals("Rotaract", spaceFor(s.tasks.single().space).name)
        assertEquals(listOf("Personal"), defaultSpaces().map { it.name })
    }

    @Test
    fun twoSpacesCantShareAName() {
        val s = demoStore()
        assertTrue(s.spaceNameTaken(" personal ")) // case and spaces around don't count
        assertFalse(s.spaceNameTaken("Personal", except = sid(1))) // its own name
        // B1: renaming to a name in use is refused and the old name stays
        assertFalse(s.updateSpace(sid(0), Spaces[0].copy(name = "PERSONAL", prompt = "New prompt")))
        assertEquals("University", Spaces[0].name)
        assertEquals("New prompt", Spaces[0].prompt) // the rest of the change is kept
        assertFalse(s.updateSpace(sid(0), Spaces[0].copy(name = "  ")))
        assertEquals("University", Spaces[0].name)
        // only the case of its own name changes, or a free name: fine
        assertTrue(s.updateSpace(sid(0), Spaces[0].copy(name = "university ")))
        assertEquals("university", Spaces[0].name)
        assertTrue(s.updateSpace(sid(0), Spaces[0].copy(name = "Uni")))
        // New space, twice: the second gets a number
        assertEquals("New space", spaceFor(s.addSpace("New space", 3)).name)
        assertEquals("New space 2", spaceFor(s.addSpace("New space", 4)).name)
        assertEquals("Personal 2", spaceFor(s.addSpace("Personal", 5)).name)
    }

    @Test
    fun aBackupWithTwoSpacesOfTheSameNameIsNumbered() {
        val s = demoStore()
        s.replaceAll(demoTasks(), demoNotes(), emptyMap(), listOf(Space("Work", 0, id = UNIVERSITY), Space("work ", 1, id = PERSONAL), Space("Work", 2, id = ROTARACT)))
        assertEquals(listOf("Work", "work 2", "Work 3"), Spaces.map { it.name })
        assertEquals("Name", freeSpaceName(" Name ", listOf("Other")))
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
        val s = demoStore()
        val ctx = focusContextOf(s.spaces, s.projects)
        val slides = s.task(tid(17))!! // "Prepare slides for the reading group"
        val thesis = s.task(tid(7))!! // in the Thesis project
        assertTrue(rank(slides, ctx).score < rank(slides).score)
        assertTrue(rank(slides, ctx).reasons.any { "can wait" in it })
        assertTrue(rank(thesis, ctx).score > rank(thesis).score)
        assertEquals("University prompt: thesis first", rank(thesis, ctx).reasons.last())
        // no prompt, no change
        s.updateSpace(sid(0), Spaces[0].copy(prompt = ""))
        assertEquals(rank(thesis).score, rank(thesis, focusContextOf(s.spaces, s.projects)).score)
    }
}
