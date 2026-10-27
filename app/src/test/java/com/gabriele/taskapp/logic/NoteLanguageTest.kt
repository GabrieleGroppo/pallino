package com.gabriele.taskapp.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteLanguageTest {
    @Test
    fun aNoteWithoutTitleTakesItsFirst25Characters() {
        // longer than 25: cut after the last word that fits, with "…"
        assertEquals("Ideas for the charity…", noteTitleFrom("Ideas for the charity dinner menu\n- risotto"))
        // 25 or less: the whole first line, without Markdown, #tags, &project or the full stop
        assertEquals("Book the room", noteTitleFrom("# Book the room\nby friday"))
        assertEquals("Ask Luca about the wine", noteTitleFrom("#dinner\n- [ ] Ask Luca about the **wine** &dinner"))
        assertEquals("Comprare il pane", noteTitleFrom("Comprare il pane."))
        assertEquals("Exactly twenty-five chars", noteTitleFrom("Exactly twenty-five chars"))
        // one word longer than 25 is cut inside
        assertEquals("Precipitevolissimevolment…", noteTitleFrom("Precipitevolissimevolmente"))
        // no comma or space before the "…"
        assertEquals("Call Luca, Marta, Giulia…", noteTitleFrom("Call Luca, Marta, Giulia, and Paolo"))
        assertEquals("New note", noteTitleFrom("  \n#tag"))
        // a title written stays
        assertEquals("Mine", buildNote(0, "Mine", "Some text here and more").title)
        assertEquals("Some text here and more", buildNote(0, "  ", "Some text here and more").title)
    }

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

    @Test
    fun starIsItalicAndUnderscoreUnderlines() {
        val segs = inlineSegments("A *soft* and _firm_ **bold** word")
        assertEquals(listOf("A ", "soft", " and ", "firm", " ", "bold", " word"), segs.map { it.text })
        assertTrue(segs[1].italic && !segs[1].underline)
        assertTrue(segs[3].underline && !segs[3].italic)
        assertTrue(segs[5].bold)
        // not inside words or numbers
        assertEquals(listOf("snake_case_name and 2*3*4"), inlineSegments("snake_case_name and 2*3*4").map { it.text })
        assertEquals("Call Luca about the menu", plainText("Call *Luca* about _the_ **menu**"))
    }
}

class ExportTest {
    @Test
    fun pallinoHasFrontMatterWithAttachedTasks() {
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
            notePallino(note, tasks),
        )
        assertEquals("charity-dinner-menu.md", noteFileName(note))
        assertEquals("charity-dinner-menu.pallino", noteFileName(note, NoteFormat.Pallino))
    }

    @Test
    fun markdownIsCleanForOtherApps() {
        val note = com.gabriele.taskapp.data.Note(
            "n-2", 0, "Thesis ideas", "- Privacy ==trade-offs==\n- [ ] Ask _Rossi_ about **datasets**, *soon*\nsnake_case stays",
            tags = listOf("thesis"),
        )
        val md = noteMarkdown(note)
        assertEquals("# Thesis ideas\n\n- Privacy trade-offs\n- [ ] Ask Rossi about **datasets**, *soon*\nsnake_case stays\n", md)
        assertFalse("---" in md)
        // read back: the heading is the title
        val back = parseNoteMarkdown(md)
        assertEquals("Thesis ideas", back.title)
        assertTrue(back.tags.isEmpty())
    }

    @Test
    fun pallinoKeepsEverything() {
        val note = com.gabriele.taskapp.data.Note("n-3", 0, "Reading", "Read _this_ and ==that==", tags = listOf("thesis"))
        val tasks = listOf(com.gabriele.taskapp.data.Task(1, 0, "Order the books", noteId = "n-3"))
        val back = parseNoteMarkdown(notePallino(note, tasks, "Thesis"))
        assertEquals("Reading", back.title)
        assertEquals("Thesis", back.project)
        assertEquals(listOf("thesis"), back.tags)
        assertEquals(listOf("Order the books"), back.tasks)
        assertEquals("Read _this_ and ==that==", back.body)
        // both zips read back
        assertEquals(1, notesFromZip(notesZip(listOf(note), tasks, NoteFormat.Pallino)).single().tags.size)
        assertEquals("Reading", notesFromZip(notesZip(listOf(note), tasks, NoteFormat.Markdown)).single().title)
    }

    @Test
    fun stripTagsMovesThemOut() {
        assertEquals("Call the caterer\n\nBudget: 30€", stripTags("Call the caterer #dinner\n\n#rotaract #club\nBudget: 30€"))
    }

    @Test
    fun aListItemThatWasOnlyTagsGoesWithThem() {
        assertEquals("- [ ] milk\n- [x] bread", stripTags("- [ ] milk #shop\n- [ ] #groceries\n- [x] bread"))
        // an empty to-do written as such stays
        assertEquals("- [ ] milk\n- [ ]", stripTags("- [ ] milk\n- [ ]"))
    }

    @Test
    fun aNoteMadeOnlyOfToDosIsAList() {
        assertTrue(isList("- [ ] milk\n- [x] bread\n\n#groceries"))
        assertFalse(isList("Shopping\n- [ ] milk"))
        assertFalse(isList("- milk\n- bread"))
        assertFalse(isList("  \n"))
    }

    @Test
    fun listItemsAndBackToText() {
        // every line becomes an item, without its mark; ticks stay
        val items = listItems("# Shopping\n- milk\n- [x] bread\n\n2. eggs\nflour")
        assertEquals(listOf("Shopping", "milk", "bread", "eggs", "flour"), items.map { it.text })
        assertEquals(listOf(false, false, true, false, false), items.map { it.done })
        // back to text: one to-do per item, empty ones dropped
        assertEquals("- [ ] milk\n- [x] bread", listBody(listOf(ListItem("milk"), ListItem("  "), ListItem(" bread ", true))))
        assertEquals("- [ ] milk\n- [x] bread", listBody(listItems("- [ ] milk\n- [x] bread")))
    }

    @Test
    fun aListWithoutTitleTakesItsItems() {
        assertEquals("milk, bread, eggs", listTitleFrom("- [ ] milk\n- [x] **bread**\n- [ ] eggs #shop"))
        assertEquals("milk, bread, eggs, flour…", listTitleFrom("- [ ] milk\n- [ ] bread\n- [ ] eggs\n- [ ] flour\n- [ ] sugar"))
        assertEquals("New list", listTitleFrom("- [ ] #shop"))
        // the title Add and the note's page give: the items for a list, the first line otherwise
        assertEquals("milk, bread", buildNote(0, "", "- [ ] milk\n- [ ] bread").title)
        assertEquals("Shopping", autoTitle("Shopping\n- [ ] milk"))
    }

    @Test
    fun tickedItemsSinkAndCanBeCleared() {
        val list = "- [x] milk\n- [ ] bread\n- [x] eggs\n- [ ] flour"
        // open ones first, then the ticked ones, each in the order they had
        assertEquals("- [ ] bread\n- [ ] flour\n- [x] milk\n- [x] eggs", sinkDone(list))
        assertEquals("- [ ] bread\n- [ ] flour", clearDone(list))
        assertEquals("- [ ] bread", clearDone("- [X] milk\n- [ ] bread"))
    }

    @Test
    fun oldLinkMarkersAreRemoved() {
        assertEquals("- [ ] Call ^ them\n- [x] Done", stripLinkMarkers("- [ ] Call ^ them ^12\n- [x] Done ^3"))
    }
}
