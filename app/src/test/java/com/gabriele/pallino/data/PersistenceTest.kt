package com.gabriele.pallino.data

import com.gabriele.pallino.ui.theme.*
import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.gabriele.pallino.logic.DayFilter
import com.gabriele.pallino.logic.NO_PROJECT
import com.gabriele.pallino.logic.TaskFilters
import com.gabriele.pallino.logic.extractTasks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PersistenceTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private fun db() = SqlitePersistence(context)

    @Test
    fun firstLaunchIsANewStartWithPersonalAlone() {
        val store = AppStore(db())
        assertTrue(store.tasks.isEmpty() && store.notes.isEmpty() && store.projects.isEmpty() && store.places.isEmpty())
        assertEquals(listOf("Personal"), Spaces.map { it.name })
        assertFalse(store.hasOwnData)
        // saved as empty, so the next launch knows it isn't new
        assertTrue(db().loadTasks()!!.isEmpty())
        assertEquals(listOf("Personal"), db().loadSpaces()!!.map { it.name })
    }

    @Test
    fun changesSurviveARestart() {
        val a = demoStore(db())
        a.addTask(Task(0, 2, "Buy flowers", day = inDays(1), time = "6:00 PM", deadline = inDays(3), deadlineTime = "11:59 PM", prio = 2, tags = listOf("a", "b"), who = "Luca", location = "Market"))
        a.addTask(Task(0, 1, "Someday: learn the guitar"))
        a.toggleTask(1)
        val groceries = a.addNote(Note("", 1, "Groceries", "- [ ] milk\n- ==eggs== #shopping", pinned = true))
        a.deleteNote(NOTE_PASSPORT)
        a.space = 2
        a.showKeyboardBar = false
        a.firstName = "Ada"
        a.lastName = "Lovelace"
        a.meetingMinutes = false
        a.cloudConnected = true
        a.showAddTiles = false

        val b = AppStore(db()) // "reopen the app"
        assertEquals(a.tasks.toList(), b.tasks.toList())
        assertEquals(a.notes.toList(), b.notes.toList())
        val t = b.tasks.first { it.title == "Buy flowers" }
        assertEquals(inDays(1), t.day)
        assertEquals(inDays(3), t.deadline)
        assertEquals("11:59 PM", t.deadlineTime)
        assertEquals(listOf("a", "b"), t.tags)
        assertNull(b.tasks.first { it.title.startsWith("Someday") }.day) // no date stays no date
        assertTrue(b.tasks.first { it.id == 1 }.done)
        assertNull(b.note(NOTE_PASSPORT))
        // the passport task stays, without its note
        assertNull(b.tasks.first { it.id == 6 }.noteId)
        assertEquals(2, b.space)
        assertFalse(b.showKeyboardBar)
        assertEquals("Ada", b.firstName)
        assertEquals("AL", b.initials)
        assertEquals(false, b.meetingMinutes)
        assertTrue(b.cloudConnected)
        assertFalse(b.showAddTiles)
        // notes get UUIDs; tags move out of the text; to-dos stay text and make no tasks
        val g = b.notes.first { it.title == "Groceries" }
        assertEquals(groceries.id, g.id)
        assertEquals(36, g.id.length)
        assertEquals(listOf("shopping"), g.tags)
        assertEquals("- [ ] milk\n- ==eggs==", g.body)
        assertFalse(b.tasks.any { it.title.equals("milk", true) })
        // new ids keep counting up after a restart
        b.addTask(Task(0, 0, "Next", day = inDays(0)))
        assertEquals(b.tasks.map { it.id }.distinct().size, b.tasks.size)
    }

    @Test
    fun tasksPointToNotesOneWay() {
        val s = demoStore(db())
        val n = s.addNote(Note("", 2, "Dinner", "- [ ] Call the caterer tomorrow !!!\n- [x] Book the room\nAsk Luca about the projector by friday\nJust a thought"))
        val extracted = extractTasks(n, s.tasks).map { it.task }
        assertEquals(listOf("Call the caterer", "Ask Luca about the projector"), extracted.map { it.title })
        assertTrue(extracted.all { it.noteId == n.id && it.space == 2 })
        assertEquals(inDays(1), extracted[0].day)
        assertEquals(1, extracted[0].prio)
        extracted.forEach { s.addTask(it) }
        // extracting again finds nothing new
        assertTrue(extractTasks(n, s.tasks).isEmpty())
        assertEquals(2, s.tasksForNote(n.id).size)
        // the note's text is unchanged, and ticking a to-do doesn't touch tasks
        assertEquals(n.body, s.note(n.id)!!.body)
        s.toggleTodo(n.id, 0)
        assertTrue(s.note(n.id)!!.body.startsWith("- [x] Call the caterer"))
        assertFalse(s.tasks.first { it.title == "Call the caterer" }.done)
        // attaching and detaching by hand
        val buy = s.addTask(Task(0, 2, "Buy candles", day = inDays(0)))
        s.attachTask(buy.id, n.id)
        assertEquals(n.id, s.noteForTask(buy.id)?.id)
        s.attachTask(buy.id, null)
        assertNull(s.noteForTask(buy.id))
    }

    @Test
    fun emptyListsStayEmpty() {
        val a = demoStore(db())
        a.tasks.map { it.id }.forEach { a.deleteTask(it) }
        val b = AppStore(db())
        assertTrue(b.tasks.isEmpty())
        assertEquals(demoNotes().size, b.notes.size)
        assertEquals(3, Spaces.size) // the demo's spaces stay: nothing is reset
    }

    /** A phone on 0.5 (database v2, numeric note ids, "^12" links in to-dos) upgrades to v3. */
    @Test
    fun upgradesFromVersion2() {
        val file = context.getDatabasePath("pallino.db")
        file.parentFile?.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            db.execSQL(
                """CREATE TABLE tasks (id INTEGER PRIMARY KEY, pos INTEGER NOT NULL, space INTEGER NOT NULL, title TEXT NOT NULL,
                descr TEXT NOT NULL, due INTEGER NOT NULL, time TEXT NOT NULL, deadline INTEGER, prio INTEGER NOT NULL,
                tags TEXT NOT NULL, who TEXT NOT NULL, location TEXT NOT NULL, done INTEGER NOT NULL)""",
            )
            db.execSQL(
                """CREATE TABLE notes (id INTEGER PRIMARY KEY, pos INTEGER NOT NULL, space INTEGER NOT NULL, title TEXT NOT NULL,
                body TEXT NOT NULL, pinned INTEGER NOT NULL, tags TEXT NOT NULL DEFAULT '', tasks TEXT NOT NULL DEFAULT '')""",
            )
            db.execSQL("CREATE TABLE settings (key TEXT PRIMARY KEY, value TEXT NOT NULL)")
            val today = LocalDate.now().toEpochDay()
            // who: the codes of then ("G" you, "L" Luca)
            listOf(Triple(11, "Choose the vegetarian main", "L"), Triple(12, "Taste the starters", "G"), Triple(13, "Unrelated", "")).forEachIndexed { i, (id, title, who) ->
                db.insert("tasks", null, ContentValues().apply {
                    put("id", id); put("pos", i); put("space", 2); put("title", title); put("descr", ""); put("due", today)
                    put("time", ""); putNull("deadline"); put("prio", 4); put("tags", ""); put("who", who); put("location", ""); put("done", 0)
                })
            }
            db.insert("notes", null, ContentValues().apply {
                put("id", 2); put("pos", 0); put("space", 2); put("title", "Charity dinner")
                put("body", "- [x] Taste the starters ^12\n- [ ] Choose the vegetarian main ^11\nDessert")
                put("pinned", 1); put("tags", "dinner"); put("tasks", "12,11")
            })
            listOf("saved_tasks", "saved_notes").forEach { k -> db.execSQL("INSERT INTO settings VALUES ('$k', '1')") }
            db.version = 2
        }

        val s = AppStore(db())
        val note = s.notes.single()
        assertEquals(36, note.id.length)
        assertEquals("- [x] Taste the starters\n- [ ] Choose the vegetarian main\nDessert", note.body)
        assertEquals(listOf("dinner"), note.tags)
        assertEquals(setOf(11, 12), s.tasksForNote(note.id).map { it.id }.toSet())
        assertNull(s.tasks.first { it.id == 13 }.noteId)
        // v7 rebuilt the tasks table: dates kept
        assertTrue(s.tasks.all { it.day == inDays(0) })
        // and on to v5: the usual three spaces with no prompt, no projects yet
        assertEquals(listOf("University", "Personal", "Rotaract"), Spaces.map { it.name })
        assertTrue(Spaces.all { it.prompt.isEmpty() })
        assertTrue(s.projects.isEmpty())
        assertTrue(s.tasks.all { it.projectId == null })
        // and v6: no known locations yet
        assertTrue(s.places.isEmpty())
        // and v8: no reminders yet
        assertTrue(s.tasks.all { it.reminders.isEmpty() })
        // and v10: every note written before is text
        assertEquals(NoteType.Note, note.type)
        // and v11: who by name, and the space has the people its tasks had
        assertEquals("Luca", s.task(11)!!.who)
        assertEquals(ME, s.task(12)!!.who)
        assertEquals(listOf(Person("Luca")), Spaces[2].people)
        assertTrue(Spaces[0].people.isEmpty())
        // and v12 (v13): deadlines had no time, nothing in the archive
        assertTrue(s.tasks.all { it.deadlineTime.isEmpty() })
        assertFalse(note.archived)
    }

    @Test
    fun aDatabaseFromTheArchiveBuildsOpensAndKeepsItsArchive() {
        // builds 45 to 47 left a v12 with the archive of notes and no deadline's time: build 48 crashed opening it
        val a = AppStore(db())
        val t = a.addTask(Task(0, 0, "Hand in the report", deadline = inDays(2)))
        val old = a.addNote(Note("", 0, "Old plan", "Done with it"))
        db().writableDatabase.use { db ->
            db.execSQL("ALTER TABLE tasks DROP COLUMN deadline_time")
            db.execSQL("UPDATE notes SET archived = 1 WHERE id = ?", arrayOf(old.id))
            db.version = 12
        }
        val b = AppStore(db())
        assertEquals(inDays(2), b.task(t.id)!!.deadline)
        assertEquals("", b.task(t.id)!!.deadlineTime)
        assertTrue(b.note(old.id)!!.archived)
    }

    @Test
    fun aDatabaseFromTheDeadlineBuildsGetsTheArchive() {
        // builds 48 and 49 left a v12 without the archive: v13 has it, so the builds with the archive open it too
        AppStore(db()).addNote(Note("", 0, "Plan", "Text"))
        db().writableDatabase.use { db ->
            db.execSQL("ALTER TABLE notes DROP COLUMN archived")
            db.version = 12
        }
        val note = AppStore(db()).notes.single()
        assertEquals("Plan", note.title)
        assertFalse(note.archived)
    }

    @Test
    fun aColumnOfAnotherBuildSurvivesASave() {
        // a test build from a branch added a column this build doesn't know, then this build went over it
        val a = AppStore(db())
        val n = a.addNote(Note("", 0, "Plan", "Text"))
        db().writableDatabase.use { db ->
            db.execSQL("ALTER TABLE notes ADD COLUMN votes INTEGER NOT NULL DEFAULT 0")
            db.execSQL("UPDATE notes SET votes = 3 WHERE id = ?", arrayOf(n.id))
        }
        val b = AppStore(db())
        val new = b.addNote(Note("", 0, "Other plan", "More")) // saving rewrites the notes
        val votes = db().readableDatabase.rawQuery("SELECT id, votes FROM notes", null).use { c ->
            buildMap { while (c.moveToNext()) put(c.getString(0), c.getInt(1)) }
        }
        assertEquals(mapOf(n.id to 3, new.id to 0), votes)
    }

    @Test
    fun aListStaysAListAfterARestart() {
        val a = demoStore(db())
        val list = a.addNote(Note("", 0, "Shopping", "- [ ] milk\n- [ ] bread", type = NoteType.List))
        val text = a.addNote(Note("", 0, "Thoughts", "- [ ] milk"))
        val b = AppStore(db())
        assertEquals(NoteType.List, b.note(list.id)!!.type)
        assertEquals(NoteType.Note, b.note(text.id)!!.type)
    }

    @Test
    fun remindersSurviveARestart() {
        val a = AppStore(db())
        val at = java.time.LocalDateTime.now().plusDays(1).withHour(9).withMinute(0).withSecond(0).withNano(0)
        val t = a.addTask(Task(0, 0, "Call the dentist", day = inDays(1), time = "5:00 PM", reminders = listOf(Reminder.Before(30), Reminder.At(at))))
        assertEquals(listOf(Reminder.Before(30), Reminder.At(at)), AppStore(db()).task(t.id)!!.reminders)
        a.reminderLead = 10
        a.summaryAt = java.time.LocalTime.of(8, 30)
        val b = AppStore(db())
        assertEquals(10, b.reminderLead)
        assertEquals(java.time.LocalTime.of(8, 30), b.summaryAt)
        assertNull(b.eveningAt) // off by default
        b.eveningAt = java.time.LocalTime.of(21, 15)
        assertEquals(java.time.LocalTime.of(21, 15), AppStore(db()).eveningAt)
        b.reminderLead = null
        assertNull(AppStore(db()).reminderLead) // off stays off
    }

    @Test
    fun spacesAndProjectsSurviveARestart() {
        val a = demoStore(db())
        val i = a.addSpace("Work", 3)
        a.updateSpace(i, Spaces[i].copy(prompt = "Clients first. Admin can wait."))
        val launch = a.addProject(i, "Launch")
        val t = a.addTask(Task(0, i, "Write the press release", day = inDays(1), projectId = launch.id))
        val n = a.addNote(Note("", i, "Launch plan", "Dates", projectId = launch.id))

        val b = AppStore(db())
        assertEquals("Work", Spaces[i].name)
        assertEquals(3, Spaces[i].palette)
        assertEquals("Clients first. Admin can wait.", Spaces[i].prompt)
        assertEquals(launch, b.project(launch.id))
        assertEquals(launch.id, b.task(t.id)!!.projectId)
        assertEquals(launch.id, b.note(n.id)!!.projectId)
        assertEquals(PROJECT_DINNER, b.task(2)!!.projectId)
    }

    @Test
    fun spacesSavedWithTheSameNameAreNumberedAtLaunch() {
        AppStore(db())
        db().saveSpaces(listOf(Space("University", 0), Space("Personal", 1), Space("university", 2)))
        AppStore(db())
        assertEquals(listOf("University", "Personal", "university 2"), Spaces.map { it.name })
        assertEquals(listOf("University", "Personal", "university 2"), db().loadSpaces()!!.map { it.name }) // and saved
    }

    @Test
    fun theAppearanceSurvivesARestartAndEraseForgetsIt() {
        try {
            val a = AppStore(db())
            assertEquals(ThemeMode.System, a.theme)
            a.theme = ThemeMode.Dark
            a.lowColour = true
            Appearance.theme = ThemeMode.System // as if the app had been closed
            Appearance.lowColour = false
            val b = AppStore(db())
            assertEquals(ThemeMode.Dark, b.theme)
            assertTrue(b.lowColour)
            assertEquals("dark", b.settingsSnapshot()["theme"]) // so it's in the backup too
            assertEquals("true", b.settingsSnapshot()["lowColour"])
            b.eraseAll()
            assertEquals(ThemeMode.System, b.theme)
            assertFalse(b.lowColour)
        } finally {
            Appearance.theme = ThemeMode.System
            Appearance.lowColour = false
        }
    }

    @Test
    fun theTasksFiltersStayAsTheyWereLeft() {
        val a = demoStore(db())
        // a new phone: all spaces, completed tasks hidden
        assertEquals(-1, a.tasksSpace)
        assertEquals(TaskFilters(), a.taskFilters)
        assertTrue(a.taskFilters.hideDone)
        val f = TaskFilters(project = NO_PROJECT, prio = 2, who = "", day = DayFilter.Overdue, hideDone = false)
        a.tasksSpace = 2
        a.taskFilters = f
        val b = AppStore(db()) // "reopen the app"
        assertEquals(2, b.tasksSpace)
        assertEquals(f, b.taskFilters)
        assertEquals("false", b.settingsSnapshot()["tasksHideDone"]) // so it's in the backup too
        // a person, and anyone again
        b.taskFilters = TaskFilters(who = "Luca", project = PROJECT_DINNER)
        assertEquals(TaskFilters(who = "Luca", project = PROJECT_DINNER), AppStore(db()).taskFilters)
        // Tasks keeps showing the same space when spaces move, and all of them when it goes
        b.moveSpace(2, 0)
        assertEquals(0, b.tasksSpace)
        assertEquals(0, AppStore(db()).tasksSpace)
        assertTrue(b.deleteSpace(0, moveTo = 1))
        assertEquals(-1, b.tasksSpace)
        b.tasksSpace = 1
        b.eraseAll()
        assertEquals(-1, b.tasksSpace)
        assertEquals(TaskFilters(), b.taskFilters)
    }

    @Test
    fun knownLocationsSurviveARestart() {
        val a = demoStore(db())
        assertEquals(demoPlaces().map { it.name }, a.placeNames)
        assertTrue(a.addPlace("Gym"))
        assertFalse(a.addPlace("gym")) // already there
        a.renamePlace(a.places.first { it.name == "Home" }.id, "Home, Milan")
        a.deletePlace(a.places.first { it.name == "Campus" }.id)
        assertEquals(listOf("Home, Milan", "Main library", "Gym"), AppStore(db()).placeNames)
    }
}
