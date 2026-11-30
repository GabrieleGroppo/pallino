package com.gabriele.pallino.data.legacy

import com.gabriele.pallino.data.editor
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.gabriele.pallino.data.DataEditor
import com.gabriele.pallino.data.Backup
import com.gabriele.pallino.data.HabitProgress
import com.gabriele.pallino.data.ME
import com.gabriele.pallino.data.NoteType
import com.gabriele.pallino.data.Person
import com.gabriele.pallino.data.Place
import com.gabriele.pallino.data.PlaceId
import com.gabriele.pallino.data.Recurrence
import com.gabriele.pallino.data.Reminder
import com.gabriele.pallino.data.RepeatUnit
import com.gabriele.pallino.data.SpaceOpeningPreferences
import com.gabriele.pallino.data.Spaces
import com.gabriele.pallino.data.demoNotes
import com.gabriele.pallino.data.demoProjects
import com.gabriele.pallino.data.demoSpaces
import com.gabriele.pallino.data.demoTasks
import com.gabriele.pallino.data.inDays
import com.gabriele.pallino.data.local.PallinoDatabase
import com.gabriele.pallino.data.testPersistence
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LegacyImporterTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val legacyFile get() = context.getDatabasePath(LegacyDatabase.FILE)

    private fun import() = LegacyImporter(context, PallinoDatabase.open(context, mainThreadQueries = true)).importIfNeeded()

    /** An old database with a bit of everything the old app kept. */
    private fun oldPhone(): LegacyContents {
        val spaces = listOf(
            LegacySpace("University", 0, "The thesis comes first."),
            LegacySpace("Personal", 1),
            LegacySpace("Rotaract", 2, people = listOf(Person("Luca", "Treasurer"), Person("Marta"))),
        )
        val tasks = listOf(
            LegacyTask(
                100, 2, "Finalize the menu", "With the caterer", inDays(1), "6:00 PM", inDays(3), "11:59 PM", 1, listOf("dinner", "food"),
                "Luca", "Club", false, "note-dinner", null, "project-dinner",
                listOf(Reminder.Before(30), Reminder.At(LocalDateTime.of(2026, 11, 20, 9, 0))),
            ),
            LegacyTask(101, 2, "Choose the main", day = inDays(1), parentId = 100, projectId = "project-dinner"),
            LegacyTask(
                102, 1, "Walk", day = inDays(0), recurrence = Recurrence(RepeatUnit.Week, 2, anchorDay = 3),
                habit = HabitProgress(5, 2, 4, LocalDate.of(2026, 10, 20), LocalDate.of(2026, 10, 20)), who = ME,
            ),
            LegacyTask(103, 0, "Someday", done = true),
        )
        val notes = listOf(
            LegacyNote("note-dinner", 2, "Menu", "- [ ] Starters", pinned = true, tags = listOf("dinner"), projectId = "project-dinner"),
            LegacyNote("note-list", 1, "Shopping", "- [ ] Milk", type = NoteType.List, archived = true),
            LegacyNote("note-template", 0, "Meeting", "## Agenda", type = NoteType.Template),
        )
        // a task deleted with its subtask, whose parent is still here; it was in Rotaract (position 2 then). Deleted
        // yesterday: a fixed date would leave the trash after its 30 days, and the test with it
        val trashed = JSONObject().put("id", 1_700_000_000_000L).put("at", inDays(-1).atTime(10, 0).toString()).put("label", "Task “Old step”").put("base", 20_000)
            .put("spaceNames", JSONArray(listOf("University", "Personal", "Rotaract")))
            .put("tasks", JSONArray(listOf(JSONObject().put("id", 104).put("space", 2).put("title", "Old step").put("due", JSONObject.NULL).put("parentId", 100))))
            .put("taskIndex", 1).put("notes", JSONArray()).put("noteIndex", 0).put("projects", JSONArray()).put("projectIndex", 0)
            .put("space", JSONObject.NULL)
            .put("relinks", JSONArray(listOf(JSONObject().put("field", "Parent").put("before", "104").put("after", JSONObject.NULL).put("task", 101).put("note", JSONObject.NULL))))
        val opening = """{"enabled":true,"learnHabits":true,"rules":[{"id":"r1","space":2,"days":[1],"start":"09:00","end":"12:00","allDay":false,"enabled":true}],"habits":[{"space":1,"day":1,"hour":9,"count":3}]}"""
        return LegacyContents(
            tasks, notes, spaces,
            listOf(LegacyProject("project-dinner", 2, "Charity dinner"), LegacyProject("project-thesis", 0, "Thesis")),
            listOf(Place(PlaceId("place-home"), "Home")),
            mapOf("user_first" to "Ada", "space" to "2", "tasksSpace" to "-1", "notesSpace" to "1", "spaceOpening" to opening, "theme" to "dark"),
            listOf(trashed.toString()),
        )
    }

    @Test
    fun everythingMovesWithIdsAndTheOldFileIsKept() {
        LegacyDatabase(context).use { it.write(oldPhone()) }
        val summary = import()
        assertEquals(LegacyImporter.Summary(spaces = 3, tasks = 4, notes = 3, projects = 2, places = 1, trash = 1, settings = 6), summary)
        // the old file is kept under another name, untouched
        assertFalse(legacyFile.exists())
        assertTrue(context.getDatabasePath(LegacyImporter.KEPT).exists())
        assertEquals(4, LegacyDatabase(context, context.getDatabasePath(LegacyImporter.KEPT).path).use { it.read().tasks!!.size })

        val s = editor(testPersistence(context))
        assertEquals(listOf("University", "Personal", "Rotaract"), Spaces.map { it.name })
        val rotaract = Spaces[2]
        assertEquals(listOf(Person("Luca", "Treasurer"), Person("Marta")), rotaract.people)
        assertEquals("The thesis comes first.", Spaces[0].prompt)
        val menu = s.tasks.first { it.title == "Finalize the menu" }
        assertEquals(rotaract.id, menu.space)
        assertEquals(36, menu.id.value.length)
        assertEquals(inDays(1), menu.day)
        assertEquals(inDays(3), menu.deadline)
        assertEquals("11:59 PM", menu.deadlineTime)
        assertEquals(listOf("dinner", "food"), menu.tags)
        assertEquals(listOf(Reminder.Before(30), Reminder.At(LocalDateTime.of(2026, 11, 20, 9, 0))), menu.reminders)
        assertEquals("Menu", s.note(menu.noteId)!!.title)
        assertEquals("Charity dinner", s.project(menu.projectId)!!.name)
        assertEquals(menu.id, s.tasks.first { it.title == "Choose the main" }.parentId)
        val walk = s.tasks.first { it.title == "Walk" }
        assertEquals(Recurrence(RepeatUnit.Week, 2, anchorDay = 3), walk.recurrence)
        assertEquals(5, walk.habit.total)
        assertEquals(ME, walk.who)
        assertTrue(s.tasks.first { it.title == "Someday" }.done)
        assertTrue(s.notes.first { it.title == "Shopping" }.archived)
        assertTrue(s.notes.first { it.title == "Meeting" }.isTemplate)
        assertEquals(listOf("Home"), s.places.map { it.name })
        // the preferences that named a space by position name it by id
        assertEquals("Ada", s.firstName)
        assertEquals(rotaract.id, s.space)
        assertNull(s.overviewSpace) // Tasks' then: Notes had its own
        assertEquals(rotaract.id, s.spaceOpening.rules.single().space)
        assertEquals(Spaces[1].id, s.spaceOpening.habits.single().space)
        // the trash comes too, and putting it back puts the step back under its parent, in Rotaract
        val entry = s.trash.single()
        assertEquals(mapOf(Spaces[0].id to "University", Spaces[1].id to "Personal", rotaract.id to "Rotaract"), entry.spaceNames)
        assertTrue(s.restore(entry.id))
        val step = s.tasks.first { it.title == "Old step" }
        assertEquals(rotaract.id, step.space)
        assertEquals(menu.id, step.parentId)
    }

    @Test
    fun itHappensOnceAndNeverOverAnInstallInUse() {
        LegacyDatabase(context).use { it.write(oldPhone()) }
        assertNotNull(import())
        editor(testPersistence(context)).addTask(com.gabriele.pallino.data.Task(com.gabriele.pallino.data.TaskId(""), Spaces[0].id, "Written after"))
        // the old file coming back (a restore of Android's backup, say) doesn't replace what is here
        File(context.getDatabasePath(LegacyImporter.KEPT).path).copyTo(legacyFile)
        assertNull(import())
        assertTrue(editor(testPersistence(context)).tasks.any { it.title == "Written after" })
    }

    @Test
    fun aNewInstallHasNothingToImport() {
        assertNull(import())
        assertEquals(listOf("Personal"), editor(testPersistence(context)).let { Spaces.map { it.name } })
    }

    @Test
    fun aFailureLeavesBothDatabasesAsTheyWere() {
        LegacyDatabase(context).use { it.write(oldPhone()) }
        val db = PallinoDatabase.open(context, mainThreadQueries = true)
        val broken = LegacyMapper.map(oldPhone()).let {
            // two tasks with the same id: the second overwrites the first, and reading back finds a difference
            Backup.Contents(it.tasks + it.tasks.first().copy(title = "Twin"), it.notes, it.settings, "", it.spaces, it.projects, it.places, it.trash)
        }
        assertTrue(runCatching { LegacyImporter(context, db).write(broken) }.isFailure)
        assertNull(db.data().meta(LegacyImporter.MARKER))
        assertTrue(db.data().tasks().isEmpty())
        assertTrue(legacyFile.exists())
        // and the next start tries again, and succeeds
        assertNotNull(import())
    }

    @Test
    fun theOldDemoFileReadsAsTheSampleData() {
        val text = javaClass.classLoader!!.getResource("legacy/pallino-demo-v4.json").readText()
        val old = Backup.read(text)
        assertEquals(demoSpaces().map { it.name to it.prompt }, old.spaces.map { it.name to it.prompt })
        assertEquals(demoProjects().map { it.id to it.name }, old.projects.map { it.id to it.name })
        assertEquals(demoNotes().map { it.copy(space = old.spaces[0].id) }, old.notes.map { it.copy(space = old.spaces[0].id) })
        val byTitle = old.tasks.associateBy { it.title }
        demoTasks().forEach { t ->
            val m = byTitle.getValue(t.title)
            assertEquals(t.title, t.copy(id = m.id, space = m.space, parentId = m.parentId), m)
            assertEquals(demoSpaces().first { it.id == t.space }.name, old.spaces.first { it.id == m.space }.name)
            assertEquals(demoTasks().firstOrNull { it.id == t.parentId }?.title, old.tasks.firstOrNull { it.id == m.parentId }?.title)
        }
    }

    @Test
    fun theSettingsOfOldBackupsFollowTheirSpaces() {
        val spaces = LegacyMapper.map(LegacyContents(null, null, listOf(LegacySpace("A"), LegacySpace("B")))).spaces
        val mapped = LegacyMapper.settings(mapOf("space" to "1", "tasksSpace" to "-1", "notesSpace" to "7", "theme" to "light"), spaces)
        assertEquals(spaces[1].id.value, mapped["space"])
        assertEquals("", mapped["tasksSpace"])
        assertEquals("", mapped["notesSpace"])
        assertEquals("light", mapped["theme"])
        assertEquals(SpaceOpeningPreferences(), SpaceOpeningPreferences.read(LegacyMapper.settings(mapOf("spaceOpening" to "nonsense"), spaces)["spaceOpening"]))
    }
}
