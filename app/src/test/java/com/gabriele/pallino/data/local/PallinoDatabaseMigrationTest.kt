package com.gabriele.pallino.data.local

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.gabriele.pallino.data.TaskId
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Each version of the database opens the one before it, from the schemas exported in app/schemas. */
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
        val db = Room.databaseBuilder(ApplicationProvider.getApplicationContext(), PallinoDatabase::class.java, FILE)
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
        val db = Room.databaseBuilder(ApplicationProvider.getApplicationContext(), PallinoDatabase::class.java, FILE)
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
        val db = Room.databaseBuilder(ApplicationProvider.getApplicationContext(), PallinoDatabase::class.java, FILE)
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
        val db = Room.databaseBuilder(ApplicationProvider.getApplicationContext(), PallinoDatabase::class.java, FILE)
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
        val db = Room.databaseBuilder(ApplicationProvider.getApplicationContext(), PallinoDatabase::class.java, FILE)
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
        val db = Room.databaseBuilder(ApplicationProvider.getApplicationContext(), PallinoDatabase::class.java, FILE)
            .allowMainThreadQueries().build()
        try {
            val note = db.data().notes().single()
            assertEquals("Groceries", note.title)
            assertEquals(null, note.createdAt)
        } finally { db.close() }
    }
}
