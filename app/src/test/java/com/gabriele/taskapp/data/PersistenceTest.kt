package com.gabriele.taskapp.data

import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PersistenceTest {
    private fun db() = SqlitePersistence(ApplicationProvider.getApplicationContext())

    @Test
    fun firstLaunchSeedsDemoDataAndSavesIt() {
        val store = AppStore(db())
        assertEquals(demoTasks().size, store.tasks.size)
        assertEquals(demoTasks().size, db().loadTasks()!!.size)
        assertEquals(demoNotes().size, db().loadNotes()!!.size)
    }

    @Test
    fun changesSurviveARestart() {
        val a = AppStore(db())
        a.addTask(Task(0, 2, "Buy flowers", day = 1, time = "6:00 PM", deadline = 3, prio = 2, tags = listOf("a", "b"), who = "L", location = "Market"))
        a.toggleTask(1)
        a.addNote(Note(0, 1, "Groceries", "- [ ] milk\n- ==eggs==", pinned = true))
        a.deleteNote(3)
        a.space = 2
        a.toolbarTop = true
        a.profileName = "Ada"

        val b = AppStore(db()) // "reopen the app"
        assertEquals(a.tasks.toList(), b.tasks.toList())
        assertEquals(a.notes.toList(), b.notes.toList())
        val t = b.tasks.first()
        assertEquals("Buy flowers", t.title)
        assertEquals(1, t.day)
        assertEquals(3, t.deadline)
        assertEquals(listOf("a", "b"), t.tags)
        assertTrue(b.tasks.first { it.id == 1 }.done)
        assertNull(b.notes.firstOrNull { it.id == 3 })
        assertEquals(2, b.space)
        assertTrue(b.toolbarTop)
        assertEquals("Ada", b.profileName)
        // new ids keep counting up after a restart
        b.addTask(Task(0, 0, "Next", day = 0))
        assertEquals(b.tasks.map { it.id }.distinct().size, b.tasks.size)
    }

    @Test
    fun emptyListsStayEmptyAndResetRestoresDemo() {
        val a = AppStore(db())
        a.tasks.map { it.id }.forEach { a.removeTask(it) }
        assertTrue(AppStore(db()).tasks.isEmpty()) // not re-seeded
        a.resetDemo()
        assertEquals(demoTasks().size, AppStore(db()).tasks.size)
        assertFalse(AppStore(db()).tasks.any { it.done })
    }
}
