package com.gabriele.taskapp.data

import com.gabriele.taskapp.logic.rankAll
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtaskTest {
    private fun store() = AppStore()

    @Test
    fun subtasksOnlyInheritTags() {
        val s = store()
        val parent = s.task(2)!! // Rotaract, P1, today 6 PM, #dinner, assigned to Luca, linked to a note
        val sub = s.addSubtask(2, Task(0, 0, "Print the menus", day = 3, tags = listOf("print")))!!
        assertEquals(2, sub.parentId)
        assertEquals(listOf("dinner", "print"), sub.tags)
        assertEquals(parent.space, sub.space)
        assertEquals(4, sub.prio)
        assertEquals(3, sub.day)
        assertEquals("", sub.who)
        assertNull(sub.noteId)
    }

    @Test
    fun treesAtAnyDepth() {
        val s = store()
        // demo: 2 → 14, 15 → 16
        assertEquals(listOf(14, 15), s.children(2).map { it.id })
        assertEquals(setOf(14, 15, 16), s.descendants(2).map { it.id }.toSet())
        assertEquals(listOf(2, 15), s.ancestors(16).map { it.id })
        assertEquals(0 to 3, s.progress(2))
        s.toggleTask(16)
        assertEquals(1 to 3, s.progress(2))
        assertEquals(1 to 1, s.progress(15))
    }

    @Test
    fun completeAndDeleteTrees() {
        val s = store()
        s.completeTree(15)
        assertTrue(s.task(15)!!.done && s.task(16)!!.done)
        assertFalse(s.task(2)!!.done)

        s.deleteKeepingSubtasks(15)
        assertNull(s.task(15))
        assertEquals(2, s.task(16)!!.parentId) // moved up one level

        s.deleteTree(2)
        assertNull(s.task(2))
        assertNull(s.task(14))
        assertNull(s.task(16))
    }

    @Test
    fun loopsInTheDataDontHang() {
        val s = store()
        s.updateTask(s.task(2)!!.copy(parentId = 16)) // 2 → 15 → 16 → 2
        assertEquals(setOf(14, 15, 16), s.descendants(2).map { it.id }.toSet())
        assertTrue(s.ancestors(16).size <= 3)
    }

    @Test
    fun focusShowsTheStepsNotTheContainer() {
        val s = store()
        val ranked = rankAll(s.tasks)
        // 2 and 4 have open subtasks: their subtasks are listed instead, close to the parent's importance
        assertFalse(ranked.any { it.task.id == 2 || it.task.id == 4 })
        val step = ranked.first { it.task.id == 14 }
        assertEquals("Part of “Finalize charity dinner menu”", step.reasons.first())
        assertTrue(step.score >= 55)
        // once all its subtasks are done, the parent comes back
        s.completeTree(15); s.toggleTask(14)
        assertTrue(rankAll(s.tasks).any { it.task.id == 2 })
    }
}
