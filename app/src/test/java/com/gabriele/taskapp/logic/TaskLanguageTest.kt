package com.gabriele.taskapp.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TaskLanguageTest {
    private val text = "Call the notary tomorrow at 5pm by friday !!! #docs"

    @Test
    fun dateMenuReplacesOnlyTheDay() {
        assertEquals("Call the notary at 5pm by friday !!! #docs next week", TaskParse(text).withDate("next week"))
        assertEquals("next week", TaskParse(TaskParse(text).withDate("next week")).dateWord)
        assertEquals("friday", TaskParse(TaskParse(text).withDate("next week")).deadlineWord)
    }

    @Test
    fun timeAndRemoval() {
        assertEquals("Call the notary tomorrow by friday !!! #docs at 9am", TaskParse(text).withTime("9am"))
        val cleared = TaskParse(text).withoutDate()
        assertEquals("Call the notary by friday !!! #docs", cleared)
        assertEquals(false, TaskParse(cleared).dateSet)
    }

    @Test
    fun priorityIsExclamationMarks() {
        assertEquals(1, TaskParse(text).prio)
        assertEquals(2, TaskParse("Buy milk !!").prio)
        assertEquals(3, TaskParse("! Buy milk").prio)
        // only on their own: "Hello!" and "p1" mean nothing
        assertNull(TaskParse("Say hello! to Luca").prio)
        assertNull(TaskParse("Buy milk p1").prio)
        assertEquals("Call the notary tomorrow at 5pm by friday #docs !", TaskParse(text).withPrio(3))
        assertNull(TaskParse(TaskParse(text).withPrio(null)).prio)
        assertEquals("Buy milk !!", TaskParse("Buy milk").withPrio(2))
        assertEquals("Call the notary", TaskParse(text).toTask(0).title)
        assertEquals("!!! Urgent", prioLabel(1))
    }

    @Test
    fun ampersandIsTheProject() {
        val p = TaskParse("Book the venue &charity-dinner tomorrow")
        assertEquals("charity-dinner", p.projectToken)
        assertEquals("Book the venue", p.toTask(0).title)
        assertEquals(projectKey("Charity dinner"), projectKey(p.projectToken!!))
        // not inside words, and a lone & stays text
        assertNull(TaskParse("R&D budget").projectToken)
        assertNull(TaskParse("Tom & Jerry").projectToken)
        assertNull(TaskParse("Fish &amp; chips").projectToken)
        assertEquals("Book the venue tomorrow &Thesis", p.withProject("Thesis"))
        assertEquals("cha", projectTokenAtCursor("Book &cha", 9))
        assertEquals("", projectTokenAtCursor("Book &", 6))
        assertNull(projectTokenAtCursor("Book &cha now", 13))
        assertEquals("Charity dinner", projectNameFrom("charity-dinner"))
    }

    @Test
    fun knownLocationsCanHaveSpaces() {
        val places = listOf("Main library", "Home")
        val p = TaskParse("Return the books at the main library tomorrow", places)
        assertEquals("Main library", p.locVal)
        assertEquals("Return the books", p.toTask(0).title)
        assertEquals("Main library", p.toTask(0).location)
        // without the list, only one word is taken
        assertEquals("Main", TaskParse("Return the books at the main library").locVal)
        assertEquals("Home", TaskParse("Water plants at home", places).locVal)
        assertEquals("li", placeAtCursor("Return the books at the li", 26))
        assertNull(placeAtCursor("Return the books", 16))
        assertEquals("", placeAtCursor("Meet at ", 8))
    }

    @Test
    fun noDateMeansNoDate() {
        assertNull(TaskParse("Buy milk #home").toTask(0).day) // Inbox, not today
        assertEquals(0, TaskParse("Buy milk at 6pm").toTask(0).day) // a time alone means today
        assertEquals(TaskParse("Buy milk by fri").toTask(0).deadline, TaskParse("Buy milk by fri").toTask(0).day)
    }

    @Test
    fun pickedDateIsUnderstood() {
        val p = TaskParse("Buy milk 3/11")
        assertEquals("3/11", p.dateWord)
        assertEquals("Buy milk", p.toTask(0).title)
    }
}
