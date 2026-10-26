package com.gabriele.taskapp.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TaskLanguageTest {
    private val text = "Call the notary tomorrow at 5pm by friday p1 #docs"

    @Test
    fun dateMenuReplacesOnlyTheDay() {
        assertEquals("Call the notary at 5pm by friday p1 #docs next week", TaskParse(text).withDate("next week"))
        assertEquals("next week", TaskParse(TaskParse(text).withDate("next week")).dateWord)
        assertEquals("friday", TaskParse(TaskParse(text).withDate("next week")).deadlineWord)
    }

    @Test
    fun timeAndRemoval() {
        assertEquals("Call the notary tomorrow by friday p1 #docs at 9am", TaskParse(text).withTime("9am"))
        val cleared = TaskParse(text).withoutDate()
        assertEquals("Call the notary by friday p1 #docs", cleared)
        assertEquals(false, TaskParse(cleared).dateSet)
    }

    @Test
    fun priorityMenu() {
        assertEquals("Call the notary tomorrow at 5pm by friday #docs p3", TaskParse(text).withPrio(3))
        assertNull(TaskParse(TaskParse(text).withPrio(null)).prio)
        assertEquals("Buy milk p2", TaskParse("Buy milk").withPrio(2))
    }

    @Test
    fun pickedDateIsUnderstood() {
        val p = TaskParse("Buy milk 3/11")
        assertEquals("3/11", p.dateWord)
        assertEquals("Buy milk", p.toTask(0).title)
    }
}
