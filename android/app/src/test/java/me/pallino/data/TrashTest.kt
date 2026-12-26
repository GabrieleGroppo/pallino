package me.pallino.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TrashTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun everything(s: DataEditor) = listOf(s.tasks.toSet(), s.notes.toSet(), s.projects.toSet(), Spaces.toList())

    @Test
    fun aDeletedTaskComesBackWhereItWas() {
        val s = demoStore()
        val before = s.tasks.toList()
        val t = before[3]
        val id = s.deleteTask(t.id)
        assertNull(s.task(t.id))
        assertEquals("Task “${t.title}”", s.trash.single().label)
        assertTrue(s.restore(id))
        assertEquals(before, s.tasks.toList())
        assertTrue(s.trash.isEmpty())
        assertFalse(s.restore(id)) // only once
    }

    @Test
    fun subtasksGoAndComeBackWithTheirParent() {
        val s = demoStore()
        val before = s.tasks.toSet()
        val kids = s.tasks.filter { it.parentId == tid(4) }.map { it.id }
        s.restore(s.deleteTree(tid(4)))
        assertEquals(before, s.tasks.toSet())
        // kept one level up, then back under it
        val id = s.deleteKeepingSubtasks(tid(4))
        assertTrue(kids.all { s.task(it)!!.parentId == null })
        s.restore(id)
        assertEquals(before, s.tasks.toSet())
    }

    @Test
    fun aNoteAndAProjectGetTheirLinksBack() {
        val s = demoStore()
        val before = everything(s)
        val note = s.deleteNote(NOTE_THESIS)
        assertTrue(s.tasks.none { it.noteId == NOTE_THESIS })
        val project = s.deleteProject(PROJECT_DINNER)
        assertTrue(s.tasks.none { it.projectId == PROJECT_DINNER } && s.notes.none { it.projectId == PROJECT_DINNER })
        // in any order
        s.restore(note)
        s.restore(project)
        assertEquals(before, everything(s))
    }

    /** Two notes could be made into one before 0.31: the one that went can still be in the trash. */
    @Test
    fun aNoteMergedByAnEarlierVersionComesBackWithItsTasks() {
        val s = demoStore(testPersistence(context))
        val ideas = s.note(NOTE_DINNER_IDEAS)!!
        val tasks = s.tasks.filter { it.noteId == NOTE_DINNER_IDEAS || it.noteId == NOTE_DINNER }.associate { it.id to it.noteId }
        val moved = tasks.filterValues { it == NOTE_DINNER_IDEAS }.keys
        moved.forEach { s.attachTask(it, NOTE_DINNER) }
        s.deleteNote(NOTE_DINNER_IDEAS)
        testPersistence(context).saveTrash(listOf(s.trash.single().copy(
            relinks = moved.map { Relink(LinkField.Note, NOTE_DINNER_IDEAS.value, NOTE_DINNER.value, taskId = it) },
        )))
        val again = editor(testPersistence(context))
        assertNull(again.note(NOTE_DINNER_IDEAS))
        assertTrue(again.restore(again.trash.single().id))
        assertEquals(ideas, again.note(NOTE_DINNER_IDEAS))
        assertEquals(tasks, again.tasks.filter { it.id in tasks }.associate { it.id to it.noteId })
    }

    @Test
    fun aSpaceWithEverythingInIt() {
        val s = demoStore()
        val before = everything(s)
        val n = s.tasks.count { it.space == sid(2) }
        val m = s.notes.count { it.space == sid(2) }
        assertTrue(s.deleteSpace(sid(2)))
        assertEquals("Space “Rotaract” with $n tasks and $m notes", s.trash[0].label)
        s.restore(s.trash[0].id)
        assertEquals(before, everything(s)) // the last one comes back where it was
    }

    @Test
    fun aSpaceComesBackLastAndOthersAreFoundByName() {
        val s = demoStore()
        val study = s.tasks.first { it.space == sid(0) && it.parentId == null }
        val dinner = s.tasks.first { it.space == sid(2) && it.parentId == null }
        val task = s.deleteTask(dinner.id)
        s.deleteSpace(sid(0)) // University and its tasks: Rotaract moves to 1
        s.restore(s.trash[0].id)
        assertEquals(listOf("Personal", "Rotaract", "University"), Spaces.map { it.name })
        assertEquals("University", spaceFor(s.tasks.first { it.title == study.title }.space).name)
        s.restore(task)
        assertEquals("Rotaract", spaceFor(s.task(dinner.id)!!.space).name)
        // a name taken in the meantime gets a number
        s.deleteSpace(sid(2))
        s.addSpace("University", 0)
        s.restore(s.trash[0].id)
        assertEquals("University 2", Spaces.last().name)
    }

    @Test
    fun anIdInUseAgainGetsANewOne() {
        val s = editor()
        val a = s.addTask(Task(tid(0), sid(0), "Parent"))
        s.addTask(Task(tid(0), sid(0), "Child", parentId = a.id))
        val id = s.deleteTree(a.id)
        // as after restoring a backup: another task has the parent's id now
        s.replaceAll(listOf(Task(a.id, sid(0), "Someone else")), emptyList(), null, listOf(Space("Personal", 1)))
        s.restore(id)
        val parent = s.tasks.first { it.title == "Parent" }
        assertNotEquals(a.id, parent.id)
        assertEquals(parent.id, s.tasks.first { it.title == "Child" }.parentId)
        assertEquals(a.id, s.tasks.first { it.title == "Someone else" }.id)
    }

    @Test
    fun daysFollowTheCalendar() {
        val s = editor()
        // deleted yesterday, when it was due tomorrow
        s.trash.add(
            Trashed(
                "Task", tasks = listOf(Task(tid(500), sid(0), "Was tomorrow", day = inDays(0), deadline = inDays(2))),
                id = 1, at = LocalDateTime.now().minusDays(1), spaceNames = mapOf(sid(0) to "Personal"),
            ),
        )
        s.restore(1)
        assertEquals(inDays(0), s.task(tid(500))!!.day)
        assertEquals(inDays(2), s.task(tid(500))!!.deadline)
    }

    @Test
    fun keptThirtyDaysAcrossRestarts() {
        val a = demoStore(testPersistence(context))
        val id = a.deleteNote(NOTE_PASSPORT)!!
        val b = editor(testPersistence(context))
        assertEquals(a.trash.toList(), b.trash.toList())
        assertTrue(b.restore(id))
        assertNotNull(b.note(NOTE_PASSPORT))
        assertEquals(NOTE_PASSPORT, b.task(tid(6))!!.noteId)
        // a deleted task's id isn't given to a new one after a restart
        val gone = b.deleteTask(tid(6))
        assertTrue(editor(testPersistence(context)).addTask(Task(tid(0), sid(0), "New")).id != tid(6))
        // older than 30 days: no longer shown, and forgotten as the app starts
        val db = testPersistence(context)
        db.saveTrash(listOf(b.trash.first { it.id == gone }.copy(at = LocalDateTime.now().minusDays(31))))
        assertTrue(editor(db).trash.isEmpty())
        assertEquals(1, testPersistence(context).loadTrash().size)
        editor(testPersistence(context)).startUp()
        assertTrue(testPersistence(context).loadTrash().isEmpty())
    }

    @Test
    fun eraseAndEmpty() {
        val s = demoStore()
        s.deleteNote(NOTE_GIFTS)
        s.deleteTask(tid(1))
        s.forget(s.trash[0].id)
        assertEquals(1, s.trash.size)
        s.emptyTrash()
        assertTrue(s.trash.isEmpty())
        s.deleteTask(tid(3))
        s.eraseAll()
        assertTrue(s.trash.isEmpty())
    }
}
