package me.pallino.data.local

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import me.pallino.data.TaskId
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Each version of the database opens the one before it, from the schemas exported in android/app/schemas. */
@RunWith(RobolectricTestRunner::class)
class PallinoDatabaseMigrationTest {
    @get:Rule val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), PallinoDatabase::class.java)

    @Test fun version2GivesTheTasksOfVersion1NoSourceAndKeepsTheRest() {
        helper.createDatabase(FILE, 1).apply {
            execSQL(
                """INSERT INTO tasks (id, space_id, position, title, description, due_day, time, deadline_day, deadline_time,
                   priority, who, location, done, note_id, parent_id, project_id, recurrence, habit)
                   VALUES ('t1', 's1', 0, 'Call Luca', 'About the report', 20760, '5:00 PM', NULL, '', 2, '', 'Office', 0,
                   'n1', NULL, NULL, NULL, '{}')""",
            )
            close()
        }
        helper.runMigrationsAndValidate(FILE, 2, true).close()
        // read back through Room and the mappers, as the app does
        val db = Room.databaseBuilder(ApplicationProvider.getApplicationContext(), PallinoDatabase::class.java, FILE).addMigrations(MIGRATION_9_10)
            .allowMainThreadQueries().build()
        try {
            val task = db.data().tasks().single()
            assertEquals("", task.source)
            assertEquals("Call Luca", task.title)
            assertEquals("5:00 PM", task.time)
            assertEquals("Office", task.location)
            assertEquals(TaskId("t1").value, task.id)
        } finally {
            db.close()
        }
    }

    @Test fun version3GivesTheTasksOfVersion2NotStartedAndKeepsTheRest() {
        helper.createDatabase(FILE, 2).apply {
            execSQL(
                """INSERT INTO tasks (id, space_id, position, title, description, due_day, time, deadline_day, deadline_time,
                   priority, who, location, done, note_id, parent_id, project_id, recurrence, habit, source)
                   VALUES ('t1', 's1', 0, 'Call Luca', '', 20760, '5:00 PM', NULL, '', 4, 'me', '', 1,
                   NULL, NULL, NULL, NULL, '{}', 'Devo chiamare Luca')""",
            )
            close()
        }
        helper.runMigrationsAndValidate(FILE, 3, true).close()
        val db = Room.databaseBuilder(ApplicationProvider.getApplicationContext(), PallinoDatabase::class.java, FILE).addMigrations(MIGRATION_9_10)
            .allowMainThreadQueries().build()
        try {
            val task = db.data().tasks().single()
            assertEquals(false, task.started)
            assertEquals(true, task.done)
            assertEquals("Devo chiamare Luca", task.source)
            assertEquals("me", task.who)
        } finally {
            db.close()
        }
    }

    @Test fun version4GivesTheTasksOfVersion3NoDuration() {
        helper.createDatabase(FILE, 3).apply {
            execSQL(
                """INSERT INTO tasks (id, space_id, position, title, description, due_day, time, deadline_day, deadline_time,
                   priority, who, location, done, started, note_id, parent_id, project_id, recurrence, habit, source)
                   VALUES ('t1', 's1', 0, 'Revise chapter 3', '', 20760, '3:00 PM', NULL, '', 2, '', '', 0, 1,
                   NULL, NULL, NULL, NULL, '{}', '')""",
            )
            close()
        }
        helper.runMigrationsAndValidate(FILE, 4, true).close()
        val db = Room.databaseBuilder(ApplicationProvider.getApplicationContext(), PallinoDatabase::class.java, FILE).addMigrations(MIGRATION_9_10)
            .allowMainThreadQueries().build()
        try {
            val task = db.data().tasks().single()
            assertEquals(null, task.durationMinutes)
            assertEquals(true, task.started)
            assertEquals(2, task.priority)
        } finally {
            db.close()
        }
    }

    private companion object {
        const val FILE = "migration-test.db"
    }

    @Test fun version5KeepsTheSpacesOfVersion4AndKnowsNoneOnTheAccount() {
        helper.createDatabase(FILE, 4).apply {
            execSQL("INSERT INTO spaces (id, position, name, palette, prompt) VALUES ('s1', 0, 'Personal', 1, 'home')")
            close()
        }
        helper.runMigrationsAndValidate(FILE, 5, true).close()
        val db = Room.databaseBuilder(ApplicationProvider.getApplicationContext(), PallinoDatabase::class.java, FILE).addMigrations(MIGRATION_9_10)
            .allowMainThreadQueries().build()
        try {
            assertEquals("home", db.data().spaces().single().prompt)
            assertEquals(emptyList<SpaceSyncEntity>(), db.data().spaceSync())
            // a space with no row hasn't reached any account yet
            assertEquals(true, kotlinx.coroutines.runBlocking { db.data().observeSpacesToSync().first() })
        } finally {
            db.close()
        }
    }
    @Test fun version6KeepsProjectsAndAddsSyncBookkeeping() {
        helper.createDatabase(FILE, 5).apply {
            execSQL("INSERT INTO projects(id,space_id,position,name) VALUES('p1','s1',0,'Project')")
            close()
        }
        helper.runMigrationsAndValidate(FILE, 6, true).close()
        val db = Room.databaseBuilder(ApplicationProvider.getApplicationContext(), PallinoDatabase::class.java, FILE).addMigrations(MIGRATION_9_10)
            .allowMainThreadQueries().build()
        try {
            assertEquals("Project", db.data().projects().single().name)
            assertEquals(emptyList<ProjectSyncEntity>(), db.data().projectSync())
            assertEquals(true, kotlinx.coroutines.runBlocking { db.data().observeProjectsToSync().first() })
        } finally { db.close() }
    }

    @Test fun version7KeepsTheNotesOfVersion6WithoutADate() {
        helper.createDatabase(FILE, 6).apply {
            execSQL("INSERT INTO notes(id,space_id,position,title,body,pinned,project_id,type,archived) VALUES('n1','s1',0,'Groceries','- [ ] milk',0,NULL,'list',0)")
            close()
        }
        helper.runMigrationsAndValidate(FILE, 7, true).close()
        val db = Room.databaseBuilder(ApplicationProvider.getApplicationContext(), PallinoDatabase::class.java, FILE).addMigrations(MIGRATION_9_10)
            .allowMainThreadQueries().build()
        try {
            val note = db.data().notes().single()
            assertEquals("Groceries", note.title)
            assertEquals(null, note.createdAt)
        } finally { db.close() }
    }

    @Test fun version8KeepsTheNotesOfVersion7AndWorksOutWhatTheirTextGives() {
        helper.createDatabase(FILE, 7).apply {
            execSQL(
                """INSERT INTO notes(id,space_id,position,title,body,pinned,project_id,type,archived,created_at)
                   VALUES('n1','s1',0,'Groceries','- [x] bread' || char(10) || '- [ ] milk #shop #food #home #market',0,NULL,'list',0,NULL)""",
            )
            execSQL("INSERT INTO note_tags(note_id,position,tag) VALUES('n1',0,'shop')")
            close()
        }
        helper.runMigrationsAndValidate(FILE, 8, true).close()
        val db = Room.databaseBuilder(ApplicationProvider.getApplicationContext(), PallinoDatabase::class.java, FILE).addMigrations(MIGRATION_9_10)
            .allowMainThreadQueries().setQueryExecutor { it.run() }.setTransactionExecutor { it.run() }.build()
        try {
            val note = db.data().notes().single()
            assertEquals("Groceries", note.title)
            // not worked out yet: the list works it out from the text until it is
            assertEquals(0, note.previewVersion)
            assertEquals(null, note.updatedAt)
            val store = RoomStore(db, io = kotlinx.coroutines.Dispatchers.Unconfined)
            val before = kotlinx.coroutines.runBlocking { store.observeNoteHeaders().first() }.single()
            assertEquals(2 to 1, before.todoTotal to before.todoDone)
            assertEquals(listOf("shop", "food", "home", "market"), before.filterTags)
            kotlinx.coroutines.runBlocking { store.deriveOldNotes() }
            val derived = db.data().notes().single()
            assertEquals(me.pallino.logic.notes.NOTE_DERIVED_VERSION, derived.previewVersion)
            assertEquals("- [x] bread\n- [ ] milk #shop #food #home #market", derived.preview)
            assertEquals(2, derived.todoTotal)
            assertEquals(1, derived.todoDone)
            // worked out, not changed: when it was last changed stays unknown
            assertEquals(null, derived.updatedAt)
            assertEquals(before, kotlinx.coroutines.runBlocking { store.observeNoteHeaders().first() }.single())
        } finally { db.close() }
    }

    @Test fun version9SpreadsTheOrderOfNotesAndTasksAndKeepsIt() {
        helper.createDatabase(FILE, 8).apply {
            listOf("c", "a", "b").forEachIndexed { i, id ->
                execSQL("INSERT INTO notes(id,space_id,position,title,body,pinned,project_id,type,archived,created_at) VALUES('$id','s1',$i,'Note $id','',0,NULL,'note',0,NULL)")
            }
            listOf("t2", "t1").forEachIndexed { i, id ->
                execSQL(
                    """INSERT INTO tasks(id,space_id,position,title,description,due_day,time,deadline_day,deadline_time,priority,who,location,done,started,note_id,parent_id,project_id,recurrence,habit,source)
                       VALUES('$id','s1',$i,'Task $id','',NULL,'',NULL,'',4,'','',0,0,NULL,NULL,NULL,NULL,'','')""",
                )
            }
            close()
        }
        helper.runMigrationsAndValidate(FILE, 9, true).close()
        val db = Room.databaseBuilder(ApplicationProvider.getApplicationContext(), PallinoDatabase::class.java, FILE).addMigrations(MIGRATION_9_10)
            .allowMainThreadQueries().setQueryExecutor { it.run() }.setTransactionExecutor { it.run() }.build()
        try {
            assertEquals(listOf("c" to 0L, "a" to ORDER_STEP, "b" to 2 * ORDER_STEP), db.data().notes().map { it.id to it.position })
            assertEquals(listOf("t2" to 0L, "t1" to ORDER_STEP), db.data().tasks().map { it.id to it.position })
            assertEquals(listOf("Note c", "Note a", "Note b"), db.data().notes().map { it.title })
        } finally { db.close() }
    }

    @Test fun version10MovesTheTextsApartAndKeepsEverythingThatBelongsSomewhere() {
        val long = "Una riga di appunti.\n".repeat(5000)
        helper.createDatabase(FILE, 9).apply {
            fun note(id: String, i: Int, body: String) = execSQL(
                "INSERT INTO notes(id,space_id,position,title,body,pinned,project_id,type,archived,created_at,preview,preview_version,todo_total,todo_done,title_line,updated_at) " +
                    "VALUES('$id','s1',$i,'Note $id',?,0,NULL,'note',0,NULL,'',0,0,0,NULL,NULL)",
                arrayOf(body),
            )
            note("n1", 0, "- [ ] milk")
            note("n2", 1, long)
            execSQL("INSERT INTO note_tags(note_id,position,tag) VALUES('n1',0,'shop'),('gone',0,'lost')")
            execSQL("INSERT INTO note_filter_tags(note_id,position,tag) VALUES('n1',0,'shop'),('gone',0,'lost')")
            fun task(id: String, i: Int, note: String?, parent: String?) = execSQL(
                """INSERT INTO tasks(id,space_id,position,title,description,due_day,time,deadline_day,deadline_time,priority,who,location,done,started,note_id,parent_id,project_id,recurrence,habit,source)
                   VALUES('$id','s1',$i,'Task $id','',NULL,'',NULL,'',4,'','',0,0,${note?.let { "'$it'" } ?: "NULL"},${parent?.let { "'$it'" } ?: "NULL"},NULL,NULL,'','')""",
            )
            task("t1", 0, "n1", null)
            task("t2", 1, "gone", "t1")
            task("t3", 2, null, "gone")
            execSQL("INSERT INTO task_tags(task_id,position,tag) VALUES('t1',0,'home'),('gone',0,'lost')")
            execSQL("INSERT INTO task_reminders(task_id,position,at,minutes_before) VALUES('t1',0,NULL,30),('gone',0,NULL,10)")
            close()
        }
        helper.runMigrationsAndValidate(FILE, 10, true, MIGRATION_9_10).close()
        val db = Room.databaseBuilder(ApplicationProvider.getApplicationContext(), PallinoDatabase::class.java, FILE).addMigrations(MIGRATION_9_10)
            .allowMainThreadQueries().setQueryExecutor { it.run() }.setTransactionExecutor { it.run() }.build()
        try {
            val dao = db.data()
            assertEquals(listOf("n1" to "- [ ] milk", "n2" to long), dao.noteBodies().map { it.noteId to it.body }.sortedBy { it.first })
            assertEquals(listOf("n1" to 0L, "n2" to 1L), dao.notes().map { it.id to it.position })
            // what belonged to nothing is gone, and the links to nothing are empty; the rest stays
            assertEquals(listOf("shop"), dao.noteTags().map { it.tag })
            assertEquals(listOf("shop"), dao.noteFilterTags().map { it.tag })
            assertEquals(listOf("home"), dao.taskTags().map { it.tag })
            assertEquals(listOf(30), dao.reminders().map { it.minutesBefore })
            assertEquals(listOf(Triple("t1", "n1", null), Triple("t2", null, "t1"), Triple("t3", null, null)), dao.tasks().map { Triple(it.id, it.noteId, it.parentId) })
            // a note gone takes its text and its tags, and its tasks lose the link
            dao.deleteNotes(listOf("n1"))
            assertEquals(listOf("n2"), dao.noteBodies().map { it.noteId })
            assertEquals(emptyList<String>(), dao.noteTags().map { it.tag })
            assertEquals(null, dao.tasks().first { it.id == "t1" }.noteId)
            // a parent gone leaves its subtasks at the top, and takes its tags and reminders
            dao.deleteTasks(listOf("t1"))
            assertEquals(null, dao.tasks().first { it.id == "t2" }.parentId)
            assertEquals(emptyList<String>(), dao.taskTags().map { it.tag })
            assertEquals(emptyList<Int?>(), dao.reminders().map { it.minutesBefore })
        } finally { db.close() }
    }

    @Test fun version11AddsThePicturesOfTheNotes() {
        helper.createDatabase(FILE, 10).close()
        helper.runMigrationsAndValidate(FILE, 11, true, MIGRATION_9_10).close()
    }

    @Test fun version13KnowsNoNoteOnTheAccount() {
        helper.createDatabase(FILE, 12).close()
        helper.runMigrationsAndValidate(FILE, 13, true, MIGRATION_9_10).close()
    }

    @Test fun version14KeepsTheTasksOfAgeUnknownAndKnowsNoneOnTheAccount() {
        helper.createDatabase(FILE, 13).apply {
            execSQL(
                """INSERT INTO tasks (id, space_id, position, title, description, due_day, time, deadline_day, deadline_time,
                   priority, duration_minutes, who, location, done, started, note_id, parent_id, project_id, recurrence, habit, source)
                   VALUES ('t1', 's1', 0, 'Call Luca', '', 20760, '5:00 PM', NULL, '', 2, NULL, 'me', '', 0, 0, NULL, NULL, NULL, NULL, '{}', '')""",
            )
            close()
        }
        helper.runMigrationsAndValidate(FILE, 14, true, MIGRATION_9_10).close()
        val db = Room.databaseBuilder(ApplicationProvider.getApplicationContext(), PallinoDatabase::class.java, FILE).addMigrations(MIGRATION_9_10)
            .allowMainThreadQueries().build()
        try {
            val task = db.data().tasks().single()
            assertEquals("Call Luca", task.title)
            assertEquals(null, task.updatedAt)
            assertEquals(listOf("t1"), db.data().tasksNeverSynced())
        } finally { db.close() }
    }

    @Test fun version15KnowsNoPictureOnTheAccount() {
        helper.createDatabase(FILE, 14).close()
        helper.runMigrationsAndValidate(FILE, 15, true, MIGRATION_9_10).close()
    }

    @Test fun version16GivesTheProjectsTheIconTheirNameSuggests() {
        helper.createDatabase(FILE, 15).apply {
            execSQL("INSERT INTO projects(id,space_id,position,name) VALUES('p1','s1',0,'Thesis')")
            execSQL("INSERT INTO projects(id,space_id,position,name) VALUES('p2','s1',1,'Misc')")
            close()
        }
        helper.runMigrationsAndValidate(FILE, 16, true, MIGRATION_9_10).close()
        val db = Room.databaseBuilder(ApplicationProvider.getApplicationContext(), PallinoDatabase::class.java, FILE).addMigrations(MIGRATION_9_10)
            .allowMainThreadQueries().build()
        try {
            assertEquals(listOf(ProjectEntity("p1", "s1", 0, "Thesis", "school"), ProjectEntity("p2", "s1", 1, "Misc", "")), db.data().projects())
        } finally { db.close() }
    }

    @Test fun version18KeepsWhatWaitsToGoWithTheTextItCameFromNotKnown() {
        helper.createDatabase(FILE, 17).apply {
            execSQL(
                """INSERT INTO note_sync(note_id,base_revision,text_base_revision,updated_at,text_updated_at,deleted_at,pending,text_pending,raw,error)
                   VALUES('n1',7,5,'2026-12-24T10:00:00Z','2026-12-24T11:00:00Z',NULL,1,1,'{}',NULL)""",
            )
            close()
        }
        helper.runMigrationsAndValidate(FILE, 18, true, MIGRATION_9_10).close()
        val db = Room.databaseBuilder(ApplicationProvider.getApplicationContext(), PallinoDatabase::class.java, FILE).addMigrations(MIGRATION_9_10)
            .allowMainThreadQueries().build()
        try {
            assertEquals(
                NoteSyncEntity("n1", 7, 5, "2026-12-24T10:00:00Z", "2026-12-24T11:00:00Z", pending = true, textPending = true, raw = "{}", textBase = null),
                db.data().noteSync(listOf("n1")).single(),
            )
        } finally { db.close() }
    }

    @Test fun version17MakesTheListsAndBookmarksNotesAndKeepsTheirText() {
        helper.createDatabase(FILE, 16).apply {
            listOf("n1" to "list", "n2" to "bookmark", "n3" to "template", "n4" to "note").forEachIndexed { i, (id, type) ->
                execSQL(
                    """INSERT INTO notes(id,space_id,position,title,pinned,project_id,type,archived,created_at)
                       VALUES('$id','s1',$i,'Title $id',0,NULL,'$type',0,NULL)""",
                )
                execSQL("INSERT INTO note_bodies(note_id,body) VALUES('$id','- [ ] milk')")
            }
            close()
        }
        helper.runMigrationsAndValidate(FILE, 17, true, MIGRATION_9_10).close()
        val db = Room.databaseBuilder(ApplicationProvider.getApplicationContext(), PallinoDatabase::class.java, FILE).addMigrations(MIGRATION_9_10)
            .allowMainThreadQueries().build()
        try {
            val notes = db.data().notes(listOf("n1", "n2", "n3", "n4")).sortedBy { it.id }
            assertEquals(listOf("note", "note", "template", "note"), notes.map { it.type })
            assertEquals(listOf("Title n1", "Title n2", "Title n3", "Title n4"), notes.map { it.title })
            assertEquals(List(4) { "- [ ] milk" }, db.data().noteBodies(listOf("n1", "n2", "n3", "n4")).map { it.body })
        } finally { db.close() }
    }

    @Test fun version12KeepsTheSyncBookkeepingAsTheOwnersWithNothingRefused() {
        helper.createDatabase(FILE, 11).apply {
            execSQL("INSERT INTO space_sync(space_id,remote_id,updated_at,deleted_at,pending) VALUES('s1','r1','2026-11-01T00:00:00Z',NULL,0)")
            execSQL("INSERT INTO project_sync(project_id,remote_id,updated_at,deleted_at,base_revision,pending) VALUES('p1','rp1','2026-11-01T00:00:00Z',NULL,4,0)")
            close()
        }
        helper.runMigrationsAndValidate(FILE, 12, true, MIGRATION_9_10).close()
        val db = Room.databaseBuilder(ApplicationProvider.getApplicationContext(), PallinoDatabase::class.java, FILE).addMigrations(MIGRATION_9_10)
            .allowMainThreadQueries().build()
        try {
            assertEquals(SpaceSyncEntity("s1", "r1", "2026-11-01T00:00:00Z", null, false), db.data().spaceSync().single())
            assertEquals(ProjectSyncEntity("p1", "rp1", "2026-11-01T00:00:00Z", null, 4, false), db.data().projectSync().single())
        } finally { db.close() }
    }
}
