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
import com.gabriele.pallino.logic.notes.heavyMath
import com.gabriele.pallino.logic.notes.ordinaryNote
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

    @Test
    fun aHeavyNoteIsReadOnceAndFindsTheSameNotes() {
        val heavy = Note(NoteId("heavy"), sid(0), "Analisi", heavyMath(150))
        // the small ones share its words, so some are similar and some aren't
        val others = (1..30).map { n -> Note(NoteId("n$n"), sid(0), "Nota $n", if (n % 3 == 0) heavyMath(1) else ordinaryNote(n)) }
        val all = listOf(heavy) + others
        // as it was: each note compared with the formula of similarity()
        val expected = others.map { it to similarity(heavy, it) }.filter { it.second >= SIMILAR_THRESHOLD }.sortedByDescending { it.second }
        val found = similarNotes(heavy, all, limit = 50) // it also warms up the JIT and the regexes
        assertEquals(expected.map { it.first.id }, found.map { it.first.id })
        assertTrue(found.isNotEmpty() && found.size < others.size)
        fun ns(f: () -> Unit): Long {
            val start = System.nanoTime()
            f()
            return System.nanoTime() - start
        }
        // the best of five, one note and thirty in turn: a pause of the machine only adds time, so the shortest run is
        // the work itself, and a slow moment of the machine slows both
        val runs = (1..5).map { ns { similarNotes(heavy, all.take(2), limit = 50) } to ns { similarNotes(heavy, all, limit = 50) } }
        val one = runs.minOf { it.first }
        val thirty = runs.minOf { it.second }
        // read once, the heavy text costs the same against one note as against thirty, and the small ones add little
        // (1.3 times here, on any machine); read again for each note, as it was, it is sixteen times. Under a
        // millisecond the clock says little, so that counts as one.
        assertTrue("against 1 note ${one / 1000} µs, against 30 ${thirty / 1000} µs", thirty < 5 * maxOf(one, 1_000_000))
    }
}
