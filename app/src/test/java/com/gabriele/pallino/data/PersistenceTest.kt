package com.gabriele.pallino.data

import com.gabriele.pallino.data.settings.AppTheme
import com.gabriele.pallino.ui.theme.*
import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.gabriele.pallino.data.legacy.LegacyContents
import com.gabriele.pallino.data.legacy.LegacyDatabase
import com.gabriele.pallino.data.legacy.LegacyImporter
import com.gabriele.pallino.data.legacy.LegacyNote
import com.gabriele.pallino.data.legacy.LegacySpace
import com.gabriele.pallino.data.legacy.LegacyTask
import com.gabriele.pallino.data.local.PallinoDatabase
import com.gabriele.pallino.logic.DayFilter
import com.gabriele.pallino.logic.NO_PROJECT
import com.gabriele.pallino.logic.TaskFilters
import com.gabriele.pallino.logic.extractTasks
import com.gabriele.pallino.data.settings.ColourMode
import com.gabriele.pallino.data.settings.NoteFont
import com.gabriele.pallino.data.settings.UiSize
import com.gabriele.pallino.data.settings.NotesLayout
import com.gabriele.pallino.data.calendar.CalendarId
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
    private fun db() = testPersistence(context)

    /** The first start on Room: the old database moves in. */
    private fun importLegacy() = LegacyImporter(context, PallinoDatabase.open(context, mainThreadQueries = true)).importIfNeeded()

    @Test
    fun firstLaunchIsANewStartWithPersonalAlone() {
        val store = editor(db())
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
        a.addTask(Task(tid(0), sid(2), "Buy flowers", day = inDays(1), time = "6:00 PM", deadline = inDays(3), deadlineTime = "11:59 PM", prio = 2, tags = listOf("a", "b"), who = "Luca", location = "Market"))
        a.addTask(Task(tid(0), sid(1), "Someday: learn the guitar"))
        a.toggleTask(tid(1))
        val groceries = a.addNote(Note(NoteId(""), sid(1), "Groceries", "- [ ] milk\n- ==eggs== #shopping", pinned = true))
        a.deleteNote(NOTE_PASSPORT)
        a.space = sid(2)
        a.showKeyboardBar = false
        a.firstName = "Ada"
        a.lastName = "Lovelace"
        a.showAddTiles = false
        a.keyboardOnAdd = false
        assertTrue(a.pullToSearch)
        a.pullToSearch = false
        a.showShortcutTiles = false
        a.quickToggleOrder = com.gabriele.pallino.data.settings.QuickToggleOrder(listOf(com.gabriele.pallino.data.settings.QuickToggle.Repeat))

        val b = editor(db()) // "reopen the app"
        assertEquals(a.tasks.toList(), b.tasks.toList())
        assertEquals(a.notes.toList(), b.notes.toList())
        val t = b.tasks.first { it.title == "Buy flowers" }
        assertEquals(inDays(1), t.day)
        assertEquals(inDays(3), t.deadline)
        assertEquals("11:59 PM", t.deadlineTime)
        assertEquals(listOf("a", "b"), t.tags)
        assertNull(b.tasks.first { it.title.startsWith("Someday") }.day) // no date stays no date
        assertTrue(b.tasks.first { it.id == tid(1) }.done)
        assertNull(b.note(NOTE_PASSPORT))
        // the passport task stays, without its note
        assertNull(b.tasks.first { it.id == tid(6) }.noteId)
        assertEquals(sid(2), b.space)
        assertFalse(b.showKeyboardBar)
        assertEquals("Ada", b.firstName)
        assertEquals("AL", b.initials)
        assertFalse(b.showAddTiles)
        assertFalse(b.keyboardOnAdd)
        assertFalse(b.pullToSearch)
        assertFalse(b.showShortcutTiles)
        assertEquals(com.gabriele.pallino.data.settings.QuickToggle.Repeat, b.quickToggleOrder.order.first())
        // notes get UUIDs; tags stay in the text; to-dos stay text and make no tasks
        val g = b.notes.first { it.title == "Groceries" }
        assertEquals(groceries.id, g.id)
        assertEquals(36, g.id.value.length)
        assertEquals(listOf("shopping"), g.tags)
        assertEquals("- [ ] milk\n- ==eggs== #shopping", g.body)
        assertFalse(b.tasks.any { it.title.equals("milk", true) })
        // new ids keep counting up after a restart
        b.addTask(Task(tid(0), sid(0), "Next", day = inDays(0)))
        assertEquals(b.tasks.map { it.id }.distinct().size, b.tasks.size)
    }

    @Test
    fun tasksPointToNotesOneWay() {
        val s = demoStore(db())
        val n = s.addNote(Note(NoteId(""), sid(2), "Dinner", "- [ ] Call the caterer tomorrow !!!\n- [x] Book the room\nAsk Luca about the projector by friday\nJust a thought"))
        val extracted = extractTasks(n, s.tasks).map { it.task }
        assertEquals(listOf("Call the caterer", "Ask Luca about the projector"), extracted.map { it.title })
        assertTrue(extracted.all { it.noteId == n.id && it.space == sid(2) })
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
        val buy = s.addTask(Task(tid(0), sid(2), "Buy candles", day = inDays(0)))
        s.attachTask(buy.id, n.id)
        assertEquals(n.id, s.noteForTask(buy.id)?.id)
        s.attachTask(buy.id, null)
        assertNull(s.noteForTask(buy.id))
    }

    @Test
    fun emptyListsStayEmpty() {
        val a = demoStore(db())
        a.tasks.map { it.id }.forEach { a.deleteTask(it) }
        val b = editor(db())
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

        assertEquals(3, importLegacy()!!.tasks)
        val s = started(db())
        val note = s.notes.single()
        assertEquals(36, note.id.value.length)
        assertEquals("- [x] Taste the starters\n- [ ] Choose the vegetarian main\nDessert", note.body)
        assertEquals(listOf("dinner"), note.tags)
        assertEquals(setOf("Choose the vegetarian main", "Taste the starters"), s.tasksForNote(note.id).map { it.title }.toSet())
        assertNull(s.tasks.first { it.title == "Unrelated" }.noteId)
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
        assertEquals("Luca", s.tasks.first { it.title == "Choose the vegetarian main" }.who)
        assertEquals(ME, s.tasks.first { it.title == "Taste the starters" }.who)
        assertEquals(listOf(Person("Luca")), Spaces[2].people)
        assertTrue(Spaces[0].people.isEmpty())
        // and v12 (v13): deadlines had no time, nothing in the archive
        assertTrue(s.tasks.all { it.deadlineTime.isEmpty() })
        assertFalse(note.archived)
    }

    @Test
    fun aDatabaseFromTheArchiveBuildsMovesWithItsArchive() {
        // builds 45 to 47 left a v12 with the archive of notes and no deadline's time: build 48 crashed opening it
        LegacyDatabase(context).use {
            it.write(LegacyContents(
                listOf(LegacyTask(7, 0, "Hand in the report", deadline = inDays(2))),
                listOf(LegacyNote("6f1c2b9e-0000-4000-8000-000000000001", 0, "Old plan", "Done with it", archived = true)),
                listOf(LegacySpace("Personal", 1)),
            ))
            it.writableDatabase.execSQL("ALTER TABLE tasks DROP COLUMN deadline_time")
            it.writableDatabase.version = 12
        }
        importLegacy()
        val b = editor(db())
        val t = b.tasks.single()
        assertEquals(inDays(2), t.deadline)
        assertEquals("", t.deadlineTime)
        assertTrue(b.notes.single().archived)
    }

    @Test
    fun aDatabaseFromTheDeadlineBuildsGetsTheArchive() {
        // builds 48 and 49 left a v12 without the archive: v13 has it, so the builds with the archive open it too
        LegacyDatabase(context).use {
            it.write(LegacyContents(emptyList(), listOf(LegacyNote("6f1c2b9e-0000-4000-8000-000000000002", 0, "Plan", "Text")), listOf(LegacySpace("Personal", 1))))
            it.writableDatabase.execSQL("ALTER TABLE notes DROP COLUMN archived")
            it.writableDatabase.version = 12
        }
        importLegacy()
        val note = editor(db()).notes.single()
        assertEquals("Plan", note.title)
        assertFalse(note.archived)
    }

    @Test
    fun aListStaysAListAfterARestart() {
        val a = demoStore(db())
        val list = a.addNote(Note(NoteId(""), sid(0), "Shopping", "- [ ] milk\n- [ ] bread", type = NoteType.List))
        val text = a.addNote(Note(NoteId(""), sid(0), "Thoughts", "- [ ] milk"))
        val b = editor(db())
        assertEquals(NoteType.List, b.note(list.id)!!.type)
        assertEquals(NoteType.Note, b.note(text.id)!!.type)
    }

    @Test
    fun remindersSurviveARestart() {
        val a = editor(db())
        val at = java.time.LocalDateTime.now().plusDays(1).withHour(9).withMinute(0).withSecond(0).withNano(0)
        val t = a.addTask(Task(tid(0), sid(0), "Call the dentist", day = inDays(1), time = "5:00 PM", reminders = listOf(Reminder.Before(30), Reminder.At(at))))
        assertEquals(listOf(Reminder.Before(30), Reminder.At(at)), editor(db()).task(t.id)!!.reminders)
        a.reminderLead = 10
        a.summaryAt = java.time.LocalTime.of(8, 30)
        val b = editor(db())
        assertEquals(10, b.reminderLead)
        assertEquals(java.time.LocalTime.of(8, 30), b.summaryAt)
        assertNull(b.eveningAt) // off by default
        b.eveningAt = java.time.LocalTime.of(21, 15)
        assertEquals(java.time.LocalTime.of(21, 15), editor(db()).eveningAt)
        b.reminderLead = null
        assertNull(editor(db()).reminderLead) // off stays off
    }

    @Test
    fun spacesAndProjectsSurviveARestart() {
        val a = demoStore(db())
        val i = a.addSpace("Work", 3)
        a.updateSpace(i, spaceFor(i).copy(prompt = "Clients first. Admin can wait."))
        val launch = a.addProject(i, "Launch")
        val t = a.addTask(Task(tid(0), i, "Write the press release", day = inDays(1), projectId = launch.id))
        val n = a.addNote(Note(NoteId(""), i, "Launch plan", "Dates", projectId = launch.id))

        val b = editor(db())
        assertEquals("Work", spaceFor(i).name)
        assertEquals(3, spaceFor(i).palette)
        assertEquals("Clients first. Admin can wait.", spaceFor(i).prompt)
        assertEquals(launch, b.project(launch.id))
        assertEquals(launch.id, b.task(t.id)!!.projectId)
        assertEquals(launch.id, b.note(n.id)!!.projectId)
        assertEquals(PROJECT_DINNER, b.task(tid(2))!!.projectId)
    }

    @Test
    fun spacesSavedWithTheSameNameAreNumberedAtLaunch() {
        editor(db())
        db().saveSpaces(listOf(Space("University", 0), Space("Personal", 1), Space("university", 2)))
        started(db())
        assertEquals(listOf("University", "Personal", "university 2"), Spaces.map { it.name })
        assertEquals(listOf("University", "Personal", "university 2"), db().loadSpaces()!!.map { it.name }) // and saved
    }

    @Test
    fun theAppearanceSurvivesARestartAndEraseForgetsIt() {
        try {
            val a = editor(db())
            assertEquals(ThemeMode.System, a.theme)
            assertEquals(NoteFont.Theme, a.noteFont)
            assertEquals(AppTheme.Pallino, a.appTheme)
            a.theme = ThemeMode.Dark
            assertEquals(ColourMode.Low, a.colour) // low colour unless the theme is Fireworks
            assertEquals(UiSize.Standard, a.size)
            a.appTheme = AppTheme.Fireworks
            assertEquals(ColourMode.Extra, a.colour)
            a.size = UiSize.Small
            assertEquals(NotesLayout.List, a.notesLayout)
            a.notesLayout = NotesLayout.Grid
            assertTrue(a.timelineCalendars.isEmpty())
            val calendars = setOf(CalendarId("com.google|ada@example.com|ada@example.com"), CalendarId("LOCAL|Phone|#3"))
            a.timelineCalendars = calendars
            assertFalse(a.othersTasks)
            a.othersTasks = true
            a.appTheme = AppTheme.MaterialYou
            a.noteFont = NoteFont.Literata
            Appearance.theme = ThemeMode.System // as if the app had been closed
            Appearance.colour = ColourMode.Low
            val b = editor(db())
            assertEquals(ThemeMode.Dark, b.theme)
            assertEquals(ColourMode.Low, b.colour) // Material You, chosen after Fireworks
            assertEquals(UiSize.Small, b.size)
            assertEquals("dark", b.settingsSnapshot()["theme"]) // so it's in the backup too
            assertEquals("low", b.settingsSnapshot()["colour"]) // what a version before themes took the colour reads
            assertEquals("true", b.settingsSnapshot()["lowColour"])
            assertEquals("small", b.settingsSnapshot()["size"])
            assertEquals(NotesLayout.Grid, b.notesLayout)
            assertEquals("grid", b.settingsSnapshot()["notesLayout"])
            assertEquals(calendars, b.timelineCalendars)
            assertEquals("[\"LOCAL|Phone|#3\",\"com.google|ada@example.com|ada@example.com\"]", b.settingsSnapshot()["timelineCalendars"])
            assertTrue(b.othersTasks)
            assertEquals("true", b.settingsSnapshot()["othersTasks"])
            assertEquals(AppTheme.MaterialYou, b.appTheme)
            assertEquals("you", b.settingsSnapshot()["appTheme"])
            assertEquals("true", b.settingsSnapshot()["materialYou"]) // what a version before themes reads
            assertEquals(NoteFont.Literata, b.noteFont)
            assertEquals("literata", b.settingsSnapshot()["noteFont"])
            b.eraseAll()
            assertEquals(ThemeMode.System, b.theme)
            assertEquals(ColourMode.Low, b.colour)
            assertEquals(UiSize.Standard, b.size)
            assertEquals(NotesLayout.List, b.notesLayout)
            assertTrue(b.timelineCalendars.isEmpty())
            assertFalse(b.othersTasks)
            assertEquals(AppTheme.Pallino, b.appTheme)
            assertEquals(NoteFont.Theme, b.noteFont)
        } finally {
            Appearance.theme = ThemeMode.System
            Appearance.colour = ColourMode.Low
        }
    }

    @Test
    fun theTasksFiltersStayAsTheyWereLeft() {
        val a = demoStore(db())
        // a new phone: all spaces, completed tasks hidden
        assertNull(a.overviewSpace)
        assertEquals(TaskFilters(), a.taskFilters)
        assertTrue(a.taskFilters.hideDone)
        val f = TaskFilters(project = NO_PROJECT, prio = 2, who = "", day = DayFilter.Overdue, hideDone = false)
        a.overviewSpace = sid(2)
        a.taskFilters = f
        val b = editor(db()) // "reopen the app"
        assertEquals(sid(2), b.overviewSpace)
        assertEquals(f, b.taskFilters)
        assertEquals("false", b.settingsSnapshot()["tasksHideDone"]) // so it's in the backup too
        // a person, and anyone again
        b.taskFilters = TaskFilters(who = "Luca", project = PROJECT_DINNER.value)
        assertEquals(TaskFilters(who = "Luca", project = PROJECT_DINNER.value), editor(db()).taskFilters)
        // Tasks keeps showing the same space when spaces move, and all of them when it goes
        b.moveSpace(2, 0)
        assertEquals(b.spaces[0].id, b.overviewSpace)
        assertEquals(b.spaces[0].id, editor(db()).overviewSpace)
        assertTrue(b.deleteSpace(b.spaces[0].id, moveTo = b.spaces[1].id))
        assertNull(b.overviewSpace)
        b.overviewSpace = b.spaces[1].id
        b.eraseAll()
        assertNull(b.overviewSpace)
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
        assertEquals(listOf("Home, Milan", "Main library", "Gym"), editor(db()).placeNames)
    }
}
