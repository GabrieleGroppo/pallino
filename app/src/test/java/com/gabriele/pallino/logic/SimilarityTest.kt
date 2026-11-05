package com.gabriele.pallino.logic

import com.gabriele.pallino.data.sid
import com.gabriele.pallino.data.tid
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.inDays
import com.gabriele.pallino.data.DataEditor
import com.gabriele.pallino.data.NOTE_DINNER
import com.gabriele.pallino.data.NOTE_DINNER_IDEAS
import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.demoNotes
import com.gabriele.pallino.data.demoStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SimilarityTest {
    private val notes = demoNotes()
    private fun n(id: NoteId) = notes.first { it.id == id }

    @Test
    fun demoDinnerNotesFindEachOtherAndNothingElse() {
        val similar = notes.associate { it.title to similarNotes(it, notes).map { (o, _) -> o.title } }
        assertEquals(listOf("Dinner menu ideas"), similar["Charity dinner – menu"])
        assertEquals(listOf("Charity dinner – menu"), similar["Dinner menu ideas"])
        // the other demo notes have no look-alikes
        assertTrue(similar.filterKeys { it !in setOf("Charity dinner – menu", "Dinner menu ideas") }.values.all { it.isEmpty() })
    }

    @Test
    fun onlyTheSameSpaceCounts() {
        val a = Note(NoteId("a"), sid(0), "Dinner menu", "- vegetarian main\n- dessert")
        val b = a.copy(id = NoteId("b"), space = sid(1))
        assertTrue(similarity(a, b) > 0.9)
        assertTrue(similarNotes(a, listOf(a, b)).isEmpty())
    }

    @Test
    fun mergeKeepsOneCopyOfSharedLines() {
        val merged = mergeNotes(n(NOTE_DINNER), n(NOTE_DINNER_IDEAS))
        assertEquals("Charity dinner – menu", merged.title)
        assertEquals(
            "- [x] Taste the starters with the caterer\n- [ ] Choose the vegetarian main\n\nDessert: **tiramisù** or fruit\n\n" +
                "## Dinner menu ideas\n- Vegetarian main: mushroom risotto\n- Dessert: tiramisù\n- Ask the caterer for a tasting",
            merged.body,
        )
        assertEquals(listOf("dinner"), merged.tags)
        assertTrue(merged.pinned)
    }

    @Test
    fun aMergedListKeepsOneTitleAndOnlyItems() {
        val list = com.gabriele.pallino.data.NoteType.List
        val groceries = Note(NoteId("a"), sid(0), "Groceries", "- [ ] milk\n- [x] bread", type = list)
        val saturday = Note(NoteId("b"), sid(0), "Saturday shopping", "- [ ] Milk\n- [ ] eggs\n  - [ ] free range\n- [x] coffee", type = list)
        val merged = mergeNotes(groceries, saturday)
        assertEquals("Groceries", merged.title)
        // no "## Saturday shopping": its items join, in the list's style, the ticked ones at the bottom
        assertEquals("- [ ] milk\n- [ ] eggs\n  - [ ] free range\n- [x] bread\n- [x] coffee", merged.body)
        // a text note folded into a list gives items, not headings
        val note = Note(NoteId("c"), sid(0), "Market", "# Market\nApples\n\n## Fruit\n- pears")
        assertEquals("- [ ] milk\n- [ ] Apples\n- [ ] pears\n- [x] bread", mergeNotes(groceries, note).body)
    }

    @Test
    fun storeMergeMovesTasksAndRemovesTheOtherNote() {
        val s = demoStore()
        val t = s.addTask(com.gabriele.pallino.data.Task(tid(0), sid(2), "Book a tasting", day = inDays(1), noteId = NOTE_DINNER_IDEAS))
        val kept = s.mergeNotes(NOTE_DINNER, NOTE_DINNER_IDEAS)!!
        assertEquals(NOTE_DINNER, kept.id)
        assertNull(s.note(NOTE_DINNER_IDEAS))
        assertEquals(NOTE_DINNER, s.tasks.first { it.id == t.id }.noteId)
        assertFalse(s.notes.any { it.title == "Dinner menu ideas" })
    }
}
