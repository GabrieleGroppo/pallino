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
        a.addNote(Note(0, 1, "Groceries", "- [ ] milk\n- ==eggs== #shopping", pinned = true))
        a.deleteNote(3)
        a.space = 2
        a.toolbarTop = true
        a.profileName = "Ada"

        val b = AppStore(db()) // "reopen the app"
        assertEquals(a.tasks.toList(), b.tasks.toList())
        assertEquals(a.notes.toList(), b.notes.toList())
        val t = b.tasks.first { it.title == "Buy flowers" }
        assertEquals(1, t.day)
        assertEquals(3, t.deadline)
        assertEquals(listOf("a", "b"), t.tags)
        assertTrue(b.tasks.first { it.id == 1 }.done)
        assertNull(b.notes.firstOrNull { it.id == 3 })
        assertEquals(2, b.space)
        assertTrue(b.toolbarTop)
        assertEquals("Ada", b.profileName)
        // the note's to-do became a linked task, and the link survived the restart
        val milk = b.tasks.first { it.title == "Milk" }
        val groceries = b.notes.first { it.title == "Groceries" }
        assertTrue(groceries.body.contains("- [ ] milk ^${milk.id}"))
        assertEquals(listOf("shopping"), groceries.tags)
        assertFalse(groceries.body.contains("#"))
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
        assertEquals(demoTasks().count { it.done }, AppStore(db()).tasks.count { it.done })
    }

    @Test
    fun todosBecomeLinkedTasksAndTicksStayInStep() {
        val s = AppStore(db())
        val n = s.addNote(Note(0, 2, "Dinner #rotaract", "- [ ] Call the caterer tomorrow p1\n- [x] Book the room\nPlain line #dinner"))
        // tags moved out of the text
        assertEquals(listOf("rotaract", "dinner"), n.tags)
        assertEquals("Dinner", n.title)
        assertFalse(n.body.contains("#"))
        // to-dos became tasks in the note's space, parsed with the task language
        val call = s.tasks.first { it.title == "Call the caterer" }
        assertEquals(2, call.space)
        assertEquals(1, call.day)
        assertEquals(1, call.prio)
        assertTrue(s.tasks.first { it.title == "Book the room" }.done)
        assertTrue(n.body.lines().first().endsWith("^${call.id}"))
        assertEquals(n.id, s.noteForTask(call.id)?.id)

        // ticking the task ticks the to-do, and the other way round
        s.toggleTask(call.id)
        assertTrue(s.notes.first { it.id == n.id }.body.lines().first().startsWith("- [x]"))
        s.toggleTodo(n.id, 0)
        assertFalse(s.tasks.first { it.id == call.id }.done)

        // committing again doesn't duplicate anything
        val count = s.tasks.size
        s.commitNote(n.id)
        assertEquals(count, s.tasks.size)

        // the link survives a restart, and removing the line keeps the relation
        val r = AppStore(db())
        val body = r.notes.first { it.id == n.id }.body.lines().drop(1).joinToString("\n")
        r.updateNote(r.notes.first { it.id == n.id }.copy(body = body))
        r.commitNote(n.id)
        assertEquals(n.id, r.noteForTask(call.id)?.id)
    }
}
