package com.gabriele.taskapp.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteLanguageTest {
    @Test
    fun tagsAreFoundButHeadingsAndLinksAreNot() {
        val body = "# Menu\n## Ideas\n- Call caterer #dinner\nSee https://x.com/a#anchor and C# notes\n\n#mytag #Dinner #ml-2"
        assertEquals(listOf("dinner", "mytag", "ml-2"), noteTags(body))
    }

    @Test
    fun tagOnlyLines() {
        assertTrue(isTagLine("#thesis #research"))
        assertFalse(isTagLine("Read about #thesis"))
        assertFalse(isTagLine("# Heading"))
    }

    @Test
    fun tagsAreStyledInline() {
        val segs = inlineSegments("Ask **Luca** about #dinner and ==budget==")
        assertEquals(listOf("Ask ", "Luca", " about ", "#dinner", " and ", "budget"), segs.map { it.text })
        assertTrue(segs[3].tag)
        assertTrue(segs[1].bold)
        assertTrue(segs[5].highlight)
    }
}

class ExportTest {
    @Test
    fun markdownHasFrontMatterWithAttachedTasks() {
        val note = com.gabriele.taskapp.data.Note(
            "n-1", 2, "Charity dinner – menu", "- [x] Taste the starters\n- [ ] Choose the vegetarian main",
            tags = listOf("dinner", "rotaract"),
        )
        val tasks = listOf(
            com.gabriele.taskapp.data.Task(11, 2, "Choose the vegetarian main", day = 1, noteId = "n-1"),
            com.gabriele.taskapp.data.Task(12, 2, "Unrelated", day = 0),
            com.gabriele.taskapp.data.Task(13, 2, "Finalize the menu", day = 0, noteId = "n-1"),
        )
        assertEquals(
            """
            ---
            Title: Charity dinner – menu
            Tags: dinner, rotaract
            Tasks: Choose the vegetarian main, Finalize the menu
            ---

            - [x] Taste the starters
            - [ ] Choose the vegetarian main

            """.trimIndent(),
            noteMarkdown(note, tasks),
        )
        assertEquals("charity-dinner-menu.md", noteFileName(note))
    }

    @Test
    fun stripTagsMovesThemOut() {
        assertEquals("Call the caterer\n\nBudget: 30€", stripTags("Call the caterer #dinner\n\n#rotaract #club\nBudget: 30€"))
    }

    @Test
    fun oldLinkMarkersAreRemoved() {
        assertEquals("- [ ] Call ^ them\n- [x] Done", stripLinkMarkers("- [ ] Call ^ them ^12\n- [x] Done ^3"))
    }
}
