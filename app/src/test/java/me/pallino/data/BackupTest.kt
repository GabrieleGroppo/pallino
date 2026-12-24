package me.pallino.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import me.pallino.logic.notePallino
import me.pallino.logic.notesFromZip
import me.pallino.logic.notesZip
import me.pallino.logic.parseNoteMarkdown
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BackupTest {
    @Test
    fun aBackupKeepsTheIconAndOneWithoutItStillReads() {
        val p = Project(ProjectId("p1"), sid(0), "Thesis", "book")
        assertEquals(p, Backup.projectFrom(Backup.projectJson(p)))
        // without an icon the JSON is the one earlier versions wrote, and read
        val plain = Backup.projectJson(p.copy(icon = ""))
        assertFalse(plain.has("icon"))
        assertEquals(p.copy(icon = ""), Backup.projectFrom(org.json.JSONObject("""{"id":"p1","space":"${sid(0).value}","name":"Thesis"}""")))
    }

    @Test
    fun aBackupSaysWhenItWasMadeByTheAppsClock() {
        val clock = java.time.Clock.fixed(java.time.Instant.parse("2026-01-02T03:04:05Z"), java.time.ZoneOffset.UTC)
        val written = Backup.write(editor(clock = clock))
        assertEquals("2026-01-02T03:04:05Z", org.json.JSONObject(written).getString("exportedAt"))
    }

    @Test fun aTaskWithAnImpossibleTimeIsReadAndLeavesTheAlarmsWorking() {
        val task = Task(tid(1), sid(0), "From a backup", day = inDays(0), deadline = inDays(0))
        val t = Backup.taskFrom(Backup.taskJson(task, 0).put("time", "17:75 PM").put("deadlineTime", "17:75 PM"), 0)
        assertEquals(inDays(0).atTime(me.pallino.logic.MORNING).minusMinutes(30), me.pallino.logic.alarms(listOf(t), inDays(0), lead = 30).single().at)
        me.pallino.logic.rank(t)
    }

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private fun db() = testPersistence(context)

    @Test
    fun newPhoneAsksForTheNameFirst() {
        val store = editor(db())
        assertFalse(store.hasUser)
        assertFalse(store.hasOwnData)
        store.isUsedBy(" Ada ", "Lovelace")
        assertTrue(store.hasUser)
        assertTrue(store.tasks.isEmpty())
        // no sample data: only Personal, no projects
        assertEquals(listOf("Personal"), Spaces.map { it.name })
        assertTrue(store.projects.isEmpty())
        val again = editor(db())
        assertTrue(again.hasUser)
        assertEquals("Ada", again.firstName)
        assertTrue(again.tasks.isEmpty())
        assertEquals(listOf("Personal"), Spaces.map { it.name })
        assertEquals(sid(0), again.space)
    }

    @Test
    fun eraseDeletesEverythingAndForgetsTheUser() {
        val store = demoStore(db())
        store.isUsedBy("Ada", "")
        store.autoBackup = false
        store.speechLanguage = "it"
        store.eraseAll()
        assertFalse(store.hasUser)
        assertTrue(store.tasks.isEmpty() && store.notes.isEmpty())
        assertTrue(store.autoBackup) // the preferences back to their defaults
        assertEquals("", store.speechLanguage)
        assertEquals(listOf("Personal"), Spaces.map { it.name })
        assertTrue(store.projects.isEmpty())
        val again = editor(db())
        assertFalse(again.hasUser)
        assertTrue(again.tasks.isEmpty() && again.notes.isEmpty())
    }

    @Test
    fun backupRoundTripsTasksNotesAndPreferences() {
        val a = demoStore(db())
        a.isUsedBy("Ada", "Lovelace")
        a.autoBackup = false
        val work = a.addSpace("Work", 5)
        a.updateSpace(work, spaceFor(work).copy(prompt = "Clients first"))
        val clients = a.addProject(work, "Clients")
        val sub = a.addSubtask(a.tasks.first { it.parentId == null }.id, Task(tid(0), sid(0), "Child", day = inDays(0), reminders = listOf(Reminder.Before(10))))!!
        val list = a.addNote(Note(NoteId(""), sid(0), "Shopping", "- milk\n- bread"))
        val text = Backup.write(a)
        assertTrue(Backup.isBackup(text))

        a.eraseAll()
        val b = Backup.read(text)
        a.replaceAll(b.tasks, b.notes, b.settings, b.spaces, b.projects, b.places)
        assertEquals("Lovelace", a.lastName)
        assertFalse(a.autoBackup)
        val reopened = editor(db())
        assertEquals(demoTasks().size + 1, reopened.tasks.size)
        assertEquals(sub.parentId, reopened.task(sub.id)?.parentId)
        assertEquals(listOf(Reminder.Before(10)), reopened.task(sub.id)?.reminders)
        assertEquals(demoNotes().map { it.id }.toSet() + list.id, reopened.notes.map { it.id }.toSet())
        assertEquals(NoteType.Note, reopened.note(list.id)!!.type)
        assertEquals(NoteType.Note, reopened.note(NOTE_THESIS)!!.type)
        assertEquals(a.tasks.map { it.noteId }, reopened.tasks.map { it.noteId })
        assertFalse(reopened.autoBackup)
        assertEquals("Clients first", spaceFor(work).prompt)
        assertEquals(clients, reopened.project(clients.id))
        assertEquals(demoPlaces(), reopened.places) // the known locations of earlier versions: only carried
        assertEquals(PROJECT_EXAMS, reopened.task(tid(4))!!.projectId)
        assertEquals(null, reopened.task(tid(8))!!.day) // a task with no date
        assertEquals(PROJECT_THESIS, reopened.note(NOTE_THESIS)!!.projectId)
    }

    /** What the pages before 0.31 kept (the bar, Home, Add's tiles, the folder shown, Tidy) is in every backup made then. */
    @Test
    fun aBackupWithThePreferencesOfThePagesThatAreGoneIsReadWithoutThem() {
        val a = demoStore(db())
        a.isUsedBy("Ada", "Lovelace")
        val b = Backup.read(Backup.write(a))
        val then = b.settings!! - "aiMode" + mapOf(
            "keyboardBar" to "false", "taskTiles" to "false", "shortcutTiles" to "false", "quickToggleOrder" to "Repeat", "notesLayout" to "grid",
            "homeSections" to "Today", "navigationOrder" to "Notes,Focus", "sharedSpaceNavigation" to "true", "tasksSpace" to sid(2).value, "tasksPrio" to "1",
            "notesTag" to "shopping", "recentSearches" to "[\"rent\"]", "timelineShowAll" to "true", "tidyAiWins" to "true", "tidyOnSave" to "true",
        )
        a.eraseAll()
        a.replaceAll(b.tasks, b.notes, then, b.spaces, b.projects, b.places)
        val reopened = editor(db())
        assertEquals("Lovelace", reopened.lastName)
        assertEquals(demoTasks().size to demoNotes().size, reopened.tasks.size to reopened.notes.size)
        // Tidy on every task meant AI was on
        assertEquals(me.pallino.data.ai.AiMode.read(null, then["extractionMode"], then["aiCloudSteps"], tidyOnSave = true), reopened.aiMode)
    }

    /** Each task as "space · title < parent · note · project", to compare stores whatever their ids. */
    private fun shapes(s: DataEditor) = s.tasks.map {
        "${spaceFor(it.space).name} · ${it.title} < ${s.task(it.parentId)?.title} · ${s.note(it.noteId)?.title} · ${s.project(it.projectId)?.name}"
    }.toSet()

    @Test
    fun anImportedBackupIsAddedToWhatIsHere() {
        val demo = demoStore()
        val theirs = shapes(demo)
        val text = Backup.write(demo, withSettings = false)
        val phone = editor(db())
        phone.isUsedBy("Ada", "")
        phone.updateSpace(sid(0), Spaces[0].copy(prompt = "Me first"))
        val work = phone.addSpace("Work", 5)
        val mine = phone.addNote(Note(NoteId(""), sid(0), "Mine", "keep me"))
        phone.addTask(Task(tid(0), work, "Mine too"))
        val ours = shapes(phone)

        assertEquals(demoTasks().size to demoNotes().size, phone.importBackup(Backup.read(text)))
        // what was here stays; Personal is shared, the other spaces come after Work
        assertEquals(listOf("Personal", "Work", "University", "Rotaract"), Spaces.map { it.name })
        assertEquals("Me first", Spaces[0].prompt)
        assertEquals("keep me", phone.note(mine.id)!!.body)
        assertEquals(ours + theirs, shapes(phone))
        assertEquals(phone.tasks.size, phone.tasks.map { it.id }.toSet().size)
        assertEquals(listOf(Person("Luca", "Treasurer"), Person("Marta", "Secretary")), Spaces[3].people)
        assertEquals("Ada", phone.firstName)
        // the same file again adds nothing
        assertEquals(0 to 0, phone.importBackup(Backup.read(text)))
        assertEquals(demoTasks().size + 1, phone.tasks.size)
        assertEquals(ours + theirs, shapes(editor(db())))
    }

    @Test
    fun aNoteChangedSinceComesInAsACopy() {
        val text = Backup.write(demoStore(), withSettings = false)
        val phone = editor(db())
        phone.isUsedBy("Ada", "")
        phone.importBackup(Backup.read(text))
        val thesis = phone.note(NOTE_THESIS)!!
        phone.updateNote(thesis.copy(body = "Rewritten"))
        val linked = phone.tasksForNote(NOTE_THESIS).size

        assertEquals(1, phone.importBackup(Backup.read(text)).second)
        assertEquals("Rewritten", phone.note(NOTE_THESIS)!!.body)
        val copy = phone.notes.single { it.title == thesis.title && it.id != NOTE_THESIS }
        assertEquals(thesis.body, copy.body)
        assertEquals(linked, phone.tasksForNote(copy.id).size)
    }

    @Test
    fun anEmptyPhoneTakesTheBackupAsItIs() {
        val a = demoStore(db())
        a.isUsedBy("Ada", "Lovelace")
        a.autoBackup = false
        val text = Backup.write(a)
        a.eraseAll()

        assertEquals(demoTasks().size to demoNotes().size, a.importBackup(Backup.read(text)))
        // the spaces in their order, not after Personal; with no user yet, the preferences too
        assertEquals(demoSpaces().map { it.name }, Spaces.map { it.name })
        assertEquals("Lovelace", a.lastName)
        assertFalse(a.autoBackup)
    }

    @Test
    fun anOlderBackupGetsItsPeopleFromItsTasks() {
        val old = """{"format":"pallino-backup","tasks":[
            {"id":1,"space":1,"title":"Call","due":null,"who":"L"},{"id":2,"space":1,"title":"Pay","due":null,"who":"G"}],
            "notes":[],"spaces":[{"name":"Home","palette":0,"prompt":""},{"name":"Club","palette":1,"prompt":""}]}"""
        val b = Backup.read(old)
        assertEquals(listOf("Luca", ME), b.tasks.map { it.who })
        val store = editor(db())
        store.replaceAll(b.tasks, b.notes, b.settings, b.spaces, b.projects, b.places)
        assertEquals(listOf(emptyList(), listOf(Person("Luca"))), Spaces.map { it.people })
        // and a new one keeps them as they are
        val s = demoStore(db())
        val again = Backup.read(Backup.write(s))
        assertEquals(listOf(Person("Luca", "Treasurer"), Person("Marta", "Secretary")), again.spaces!![2].people)
    }

    @Test
    fun rolesSurviveTheBackup() {
        val space = Space("Club", people = listOf(Person("Luca", "Prefetto"), Person("Marta")))
        assertEquals(space, Backup.spaceFrom(Backup.spaceJson(space)))
        // build 39 wrote plain names
        val old = org.json.JSONObject("{\"name\":\"Club\",\"people\":[\"Luca\"]}")
        assertEquals(listOf(Person("Luca")), me.pallino.data.legacy.LegacyBackup.space(old).people)
    }

    @Test
    fun aDeadlineKeepsItsTime() {
        val t = Task(tid(3), sid(0), "Hand in the thesis", day = inDays(2), deadline = inDays(4), deadlineTime = "11:59 PM")
        assertEquals(t, Backup.taskFrom(Backup.taskJson(t, 20_000), 20_000))
        // older backups have no time for it: any time that day
        val old = Backup.taskJson(t, 0).apply { remove("deadlineTime") }
        assertEquals("", Backup.taskFrom(old, 0).deadlineTime)
    }

    @Test
    fun aTaskKeepsTheWordsOfItsNoteItWasExtractedFrom() {
        val s = editor(db())
        s.addTask(Task(tid(0), sid(0), "Call Luca", source = "Devo chiamare Luca"))
        s.addTask(Task(tid(0), sid(0), "Typed"))
        val expected = mapOf("Call Luca" to "Devo chiamare Luca", "Typed" to "")
        fun sources(tasks: List<Task>) = tasks.associate { it.title to it.source }
        // in Room, and in the backup
        assertEquals(expected, sources(editor(db()).tasks))
        val text = Backup.write(s)
        assertEquals(expected, sources(Backup.read(text).tasks))
        // written only when there are some; version 5 had none
        val tasks = org.json.JSONObject(text).getJSONArray("tasks")
        val objects = (0 until tasks.length()).map(tasks::getJSONObject)
        assertFalse(objects.single { it.getString("title") == "Typed" }.has("source"))
        objects.forEach { it.remove("source") }
        val v5 = org.json.JSONObject(text).put("version", 5).put("tasks", tasks)
        assertEquals(mapOf("Call Luca" to "", "Typed" to ""), sources(Backup.read(v5.toString()).tasks))
    }

    @Test
    fun aNoteKeepsWhenItWasMadeAndOlderBackupsDontKnow() {
        val made = java.time.Instant.parse("2026-11-05T13:07:00Z")
        val s = editor(clock = java.time.Clock.fixed(made, java.time.ZoneOffset.UTC))
        // a new note is made now, whatever it was copied from
        val n = s.addNote(Note(NoteId(""), sid(0), "Groceries", "- [ ] milk", createdAt = java.time.Instant.EPOCH))
        assertEquals(made, n.createdAt)
        val text = Backup.write(s)
        assertEquals(made, Backup.read(text).notes.single { it.id == n.id }.createdAt)
        // version 6 had no date: the note has none, and importing it over the same note adds nothing
        val notes = org.json.JSONObject(text).getJSONArray("notes")
        (0 until notes.length()).forEach { notes.getJSONObject(it).remove("createdAt") }
        val v6 = Backup.read(org.json.JSONObject(text).put("version", 6).put("notes", notes).toString())
        assertEquals(null, v6.notes.single { it.id == n.id }.createdAt)
        val before = s.notes.size
        s.importBackup(v6)
        assertEquals(before, s.notes.size)
        assertEquals(made, s.note(n.id)!!.createdAt)
    }

    @Test
    fun aNoteFromAnOlderBackupIsText() {
        val old = org.json.JSONObject("{\"id\":\"n-1\",\"space\":0,\"title\":\"Old\",\"body\":\"- [ ] milk\",\"pinned\":false,\"tags\":[],\"projectId\":null}")
        assertEquals(NoteType.Note, Backup.noteFrom(old).type)
    }

    @Test
    fun markdownNotesImportIntoTheCurrentSpace() {
        val store = demoStore()
        val source = store.notes.first { store.tasksForNote(it.id).isNotEmpty() }
        val linked = store.tasksForNote(source.id).map { it.title }
        val parsed = parseNoteMarkdown(notePallino(source, store.tasks))
        assertEquals(source.title, parsed.title)
        assertEquals(source.tags, parsed.tags)
        assertEquals(linked, parsed.tasks)
        assertEquals(source.body.trim(), parsed.body)
        assertEquals(null, parsed.project)
        assertEquals("Thesis", parseNoteMarkdown(notePallino(source, store.tasks, "Thesis")).project)

        val fromZip = notesFromZip(notesZip(store.notes, store.tasks))
        assertEquals(store.notes.size, fromZip.size)

        val before = store.tasks.size
        store.importNotes(listOf(parsed.copy(tasks = parsed.tasks + "Brand new task")), sid(2))
        val note = store.notes.first { it.title == source.title && it.space == sid(2) }
        // the linked tasks live in another space, so they are created in space 2 too
        assertEquals(before + linked.size + 1, store.tasks.size)
        assertTrue(store.tasksForNote(note.id).any { it.title == "Brand new task" && it.space == sid(2) })
    }

    @Test
    fun plainMarkdownIsNamedByItsHeadingWhichStaysInTheText() {
        val n = parseNoteMarkdown("# Groceries\n\n- [ ] milk", "fallback")
        assertEquals("Groceries", n.title)
        // a note has no title over its text: the heading is seen where it is written
        assertEquals("# Groceries\n\n- [ ] milk", n.body)
    }
}
