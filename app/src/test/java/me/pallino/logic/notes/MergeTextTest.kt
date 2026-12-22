package me.pallino.logic.notes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val NOTE = "# Trip\n\nBook the hotel.\n\n- [ ] tickets\n- [ ] passport\n\nCall Anna."

/** Two texts written from the same one, joined: the same cases as the web's (mergeText.test.ts). */
class MergeTextTest {
    @Test
    fun theOnlySideThatChangedIsTaken() {
        assertEquals("$NOTE Soon.", mergeText(NOTE, "$NOTE Soon.", NOTE))
        assertEquals("$NOTE Soon.", mergeText(NOTE, NOTE, "$NOTE Soon."))
        assertEquals("same", mergeText(NOTE, "same", "same"))
        assertEquals("mine", mergeText("", "mine", ""))
    }

    @Test
    fun changesToDifferentLinesAreJoinedAlsoNextToEachOther() {
        val mine = NOTE.replace("Book the hotel.", "Book the hotel in Rome.")
        val theirs = NOTE.replace("- [ ] tickets", "- [x] tickets")
        val both = mine.replace("- [ ] tickets", "- [x] tickets")
        assertEquals(both, mergeText(NOTE, mine, theirs))
        assertEquals(both, mergeText(NOTE, theirs, mine))
        assertEquals("A\nB", mergeText("a\nb", "A\nb", "a\nB"))
    }

    @Test
    fun linesPutInAndTakenOutAreJoined() {
        assertEquals("a\nc\nnew\nd", mergeText("a\nb\nc\nd", "a\nc\nd", "a\nb\nc\nnew\nd"))
        assertEquals("top\na\nb\nend", mergeText("a\nb", "top\na\nb", "a\nb\nend"))
    }

    @Test
    fun twoChangesToTheSameLineAreJoinedWordByWord() {
        assertEquals("Call Anna and Marco on Tuesday", mergeText("Call Anna on Monday", "Call Anna and Marco on Monday", "Call Anna on Tuesday"))
        assertEquals("- [x] tickets for Rome", mergeText("- [ ] tickets", "- [ ] tickets for Rome", "- [x] tickets"))
        assertEquals(
            "L’estate non è finita 👩🏻‍💻 davvero",
            mergeText("L’estate è finita 👩🏻‍💻", "L’estate è finita 👩🏻‍💻 davvero", "L’estate non è finita 👩🏻‍💻"),
        )
    }

    @Test
    fun bothStayWhenBothWroteInTheSamePlaceTheirsFirst() {
        assertEquals("a\ntheirs\nmine", mergeText("a", "a\nmine", "a\ntheirs"))
        assertEquals("theirs\nmine", mergeText("", "mine", "theirs"))
        assertEquals("It is blue\nIt is green", mergeText("It is red", "It is green", "It is blue"))
    }

    @Test
    fun whatOneSideWentOnWritingIsTakenOnce() {
        assertEquals("a\nhello\nworld", mergeText("a", "a\nhello", "a\nhello\nworld"))
        assertEquals("hello wor", mergeText("", "hello wor", "hello"))
        assertEquals("one two three", mergeText("one", "one two three", "one two"))
    }

    @Test
    fun whatIsChangedStaysWhenTheOtherTookItOut() {
        assertEquals("a\nb, changed\nc", mergeText("a\nb\nc", "a\nc", "a\nb, changed\nc"))
        assertEquals("a\nb, changed\nc", mergeText("a\nb\nc", "a\nb, changed\nc", "a\nc"))
        assertTrue("c, more" in mergeText("a\nb\nc", "", "a\nb\nc, more"))
    }

    @Test
    fun withRandomChangesNoLineOfEitherSideIsLostNorRepeated() {
        val random = SeededRandom(7)
        for (round in 0 until 4000) {
            val base = List(random(12)) { "line $it" }
            fun side(name: String): List<String> {
                val lines = base.toMutableList()
                for (k in random(5) downTo 1) {
                    val at = random(lines.size + 1)
                    if (random(3) == 0 && at < lines.size) lines.removeAt(at) else lines.add(at, "$name $round $k")
                }
                return lines
            }
            val mine = side("mine")
            val theirs = side("theirs")
            val merged = mergeText(base.joinToString("\n"), mine.joinToString("\n"), theirs.joinToString("\n")).split('\n')
            (mine + theirs).filter { it.isNotEmpty() && !it.startsWith("line") }.forEach { l -> assertEquals("$round: $l", 1, merged.count { it == l }) }
            base.forEach { l ->
                val kept = merged.count { it == l }
                assertTrue("$round: $l", kept <= 1)
                if (l in mine && l in theirs) assertEquals("$round: $l", 1, kept)
            }
        }
    }

    @Test
    fun aLongNoteIsQuickWhateverChanged() {
        val base = List(20_000) { "line $it of a long note" }
        val mine = base.mapIndexed { i, l -> if (i % 50 == 0) "$l, mine" else l }
        val theirs = base.mapIndexed { i, l -> if (i % 50 == 25) "$l, theirs" else l }
        val from = System.nanoTime()
        val merged = mergeText(base.joinToString("\n"), mine.joinToString("\n"), theirs.joinToString("\n")).split('\n')
        assertEquals(400, merged.count { it.endsWith("mine") })
        assertEquals(400, merged.count { it.endsWith("theirs") })
        mergeText(base.joinToString("\n"), List(20_000) { "another $it" }.joinToString("\n"), mine.joinToString("\n"))
        assertTrue((System.nanoTime() - from) / 1_000_000 < 6000)
    }

    @Test
    fun onlyWhatDiffersChangesLineByLine() {
        assertEquals(emptyList<TextChange>(), textChanges("a\nb\nc", "a\nb\nc"))
        assertEquals(listOf(TextChange(3, 3, "!"), TextChange(13, 13, "?")), textChanges("one\ntwo\nthree", "one!\ntwo\nthree?"))
    }

    @Test
    fun oneTextBecomesTheOtherInChangesOneAfterTheOther() {
        val random = SeededRandom(11)
        val words = listOf("", "a", "b", "ab", "abc")
        fun text() = List(random(7)) { words[random(5)] }.joinToString("\n")
        repeat(20_000) {
            val a = text()
            val b = text()
            val changes = textChanges(a, b)
            assertEquals("$a → $b", b, changes.asReversed().fold(a) { t, c -> t.replaceRange(c.from, c.to, c.insert) })
            changes.zipWithNext { x, y -> assertTrue("$a → $b", y.from >= x.to) }
        }
    }

    @Test
    fun aCursorStaysWithItsWordsAsTheTextAroundItChanges() {
        val old = "one\ntwo\nthree"
        val changes = textChanges(old, "zero\none\nTWO\nthree!")
        assertEquals("zero\none".length, placeAfter(changes, "one".length))
        assertEquals("zero\none\nTWO\nth".length, placeAfter(changes, "one\ntwo\nth".length))
        // in the words replaced: at the end of what took their place
        assertEquals("zero\none\nTWO".length, placeAfter(changes, "one\nt".length))
    }
}
