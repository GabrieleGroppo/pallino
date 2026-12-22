package me.pallino.logic.notes

import me.pallino.data.TaskId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A note's lines that are tasks: how they are read, drawn, written and given to other apps. */
class NoteTaskRefsTest {
    private val a = TaskId("a1")
    private val b = TaskId("b2")

    @Test
    fun aTaskLineIsReadWithItsIdAndTitle() {
        assertEquals(TaskRef(3, a, "Call Marco"), taskRefOf("[[ts:a1|Call Marco]]", 3))
        // its title can have brackets, a "|" and links of its own
        assertEquals("See [docs](https://x.org) | now", taskRefOf("[[ts:a1|See [docs](https://x.org) | now]]")?.title)
        assertNull(taskRefOf("- [ ] Call Marco"))
        assertNull(taskRefOf("Call [[ts:a1|Marco]] today"))
        // never in a list, never under anything
        assertNull(taskRefOf("- [[ts:a1|Call Marco]]"))
        assertNull(taskRefOf("  [[ts:a1|Call Marco]]"))
        // in code, it is code
        assertEquals(listOf(a), taskRefs("[[ts:a1|One]]\n```\n[[ts:b2|Two]]\n```").map { it.id })
    }

    @Test
    fun aTaskLineIsWrittenOnOneLine() {
        assertEquals("[[ts:a1|Call Marco]]", taskRefLine(a, "Call Marco"))
        assertEquals("[[ts:a1|One two] ]]]", taskRefLine(a, "One\ntwo]]"))
        assertEquals("[[ts:a1|Untitled task]]", taskRefLine(a, " "))
    }

    @Test
    fun outsidePallinoATaskLineIsTheTodoItStandsFor() {
        val body = "# Call\n[[ts:a1|Call Marco]]\n[[ts:b2|Book]]\n[[ts:zz|Gone]]"
        val done = mapOf(a to true, b to false)
        assertEquals("# Call\n- [x] Call Marco\n- [ ] Book\n- [ ] Gone", withRefsAsTodos(body, done::get))
    }

    @Test
    fun aPieceCopiedLosesTheIds() {
        val done = mapOf(a to true)
        assertEquals("- [x] Call Marco\nnext", refsAsTodosIn("[[ts:a1|Call Marco]]\nnext", done::get))
        // cut in the middle: what is left of the link goes
        assertEquals("- [ ] Call Ma", refsAsTodosIn("[[ts:a1|Call Ma", done::get))
        assertEquals("see Call Marco", refsAsTodosIn("see [[ts:a1|Call Marco]]", done::get))
    }

    @Test
    fun aTaskRenamedRenamesItsLinesAndOneGoneIsATodoAgain() {
        val body = "[[ts:a1|Old]]\n[[ts:b2|Other]]"
        assertEquals("[[ts:a1|New]]\n[[ts:b2|Other]]", withRefRetitled(body, a, "New"))
        assertEquals(body, withRefRetitled(body, a, "Old"))
        assertEquals("- [x] Old\n[[ts:b2|Other]]", withRefUnlinked(body, a, done = true))
    }

    @Test
    fun linesThatCanBeTasks() {
        val body = "# Plan\n- [ ] call Marco friday\n  - [x] book\n\n1. pay\n> quote\nplain words\n[[ts:a1|Done]]\n- \n```\ncode\n```"
        val lines = taskLinesIn(body, 0, 12)
        assertEquals(
            listOf(
                TaskLine(1, "", "call Marco friday", false), TaskLine(2, "  ", "book", true),
                TaskLine(4, "", "pay", false), TaskLine(6, "", "plain words", false),
            ),
            lines,
        )
        // out of their list, a sub-item too
        val made = mapOf(1 to (a to "Call Marco"), 2 to (b to "Book"))
        assertEquals(
            "# Plan\n[[ts:a1|Call Marco]]\n[[ts:b2|Book]]\n\n1. pay",
            withTaskLines(body, lines, made).split('\n').take(5).joinToString("\n"),
        )
    }

    @Test
    fun previewATaskIsABlockOfItsOwnBetweenTwoLists() {
        val all = parseBlocks("- one\n[[ts:a1|Call Marco]]\n- two")
        assertEquals(listOf(BlockKind.Bullet, BlockKind.Task, BlockKind.Bullet), all.map { it.kind })
        val blocks = all.filter { it.kind == BlockKind.Task }
        assertEquals(BlockKind.Task, blocks.single().kind)
        assertEquals("Call Marco", blocks.single().text)
        assertEquals("a1", blocks.single().task)
        assertTrue(!blocks.single().done)
    }

    private fun room(lines: Int) = { e: LiveMarkdown.Embed -> if (e.kind == LiveMarkdown.EmbedKind.Task) lines else 0 }

    @Test
    fun liveATaskIsABlockDrawnWholeWithTheCursorOnIt() {
        val text = "Plan\n[[ts:a1|Call Marco]]\nafter"
        val live = LiveMarkdown.of(text, revealed = 1..1, room = room(1))
        val e = live.embeds.single()
        assertEquals(LiveMarkdown.EmbedKind.Task, e.kind)
        assertEquals("a1", e.info)
        assertEquals("Call Marco", e.source)
        assertTrue(e.drawn)
        assertEquals("Plan\n${LiveMarkdown.KEPT}\nafter", live.shown)
        // no room for it: not drawn, its line as a list item
        assertTrue(LiveMarkdown.of(text).embeds.none { it.drawn })
    }

    @Test
    fun liveKeysAroundATaskBlock() {
        val text = "Plan\n[[ts:a1|Call]]\nafter"
        val live = LiveMarkdown.of(text, room = room(1))
        val e = live.embeds.single()
        // Backspace right after it: the block goes, with its line
        assertEquals(FormattedText("Plan\nafter", 5), live.keptWhole(text, text.removeRange(e.end - 1, e.end), e.end - 1))
        // and from the start of the line under it
        assertEquals(FormattedText("Plan\nafter", 5), live.keptWhole(text, text.removeRange(e.end, e.end + 1), e.end))
        // words typed right after it: on a line of their own, under it
        val typed = text.substring(0, e.end) + "x" + text.substring(e.end)
        assertEquals(FormattedText(text.substring(0, e.end) + "\nx" + text.substring(e.end), e.end + 2), live.keptWhole(text, typed, e.end + 1))
        // right before it: over it
        val over = text.substring(0, e.start) + "y" + text.substring(e.start)
        assertEquals(FormattedText(text.substring(0, e.start) + "y\n" + text.substring(e.start), e.start + 1), live.keptWhole(text, over, e.start + 1))
        // Enter after it is only a new line
        val enter = text.substring(0, e.end) + "\n" + text.substring(e.end)
        assertNull(live.keptWhole(text, enter, e.end + 1))
    }

    @Test
    fun aBlockMadeOnAddTakesAnEmptyLineOrGoesUnderOne() {
        assertEquals("a\n[[ts:a1|T]]\nb" to 13, withTaskBlockAt("a\n- [ ] \nb", 4, a, "T"))
        assertEquals("a\n[[ts:a1|T]]\nb" to 13, withTaskBlockAt("a\n\nb", 2, a, "T"))
        // under a list's item: out of the list, not in it
        assertEquals("  - x\n[[ts:a1|T]]" to 17, withTaskBlockAt("  - x", 1, a, "T"))
        assertEquals("[[ts:a1|T]]" to 11, withTaskBlockAt("", 0, a, "T"))
    }

    @Test
    fun theCursorIsNeverOnATask() {
        val text = "Plan\n[[ts:a1|One]]\n[[ts:b2|Two]]\nafter"
        val one = text.indexOf("[[ts:a1")
        // at a task's end, or on its line: the first line under it that isn't a task
        assertEquals(text to text.indexOf("after"), caretOffTaskLines(text, one + 5))
        assertEquals(text to text.indexOf("after"), caretOffTaskLines(text, text.indexOf("\nafter")))
        // at its start, under words: the end of those words
        assertEquals(text to 4, caretOffTaskLines(text, one))
        // a task that ends the text: a new line under it
        assertEquals("[[ts:a1|One]]\n" to 14, caretOffTaskLines("[[ts:a1|One]]", 13))
        assertEquals("[[ts:a1|One]]\n" to 14, caretOffTaskLines("[[ts:a1|One]]", 0))
        assertNull(caretOffTaskLines(text, 2))
    }

    @Test
    fun takingATaskOffTheNoteTakesOnlyItsLines() {
        val body = "Plan\n[[ts:a1|Call Marco]]\n- [ ] milk\n[[ts:b2|Email Rossi]]\n[[ts:a1|Call Marco]]"
        assertEquals("Plan\n- [ ] milk\n[[ts:b2|Email Rossi]]", withoutRef(body, TaskId("a1")))
        assertEquals(body, withoutRef(body, TaskId("zz")))
    }
}
