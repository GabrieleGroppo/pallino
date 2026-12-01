package com.gabriele.pallino.logic

import com.gabriele.pallino.logic.notes.inlineSegments
import com.gabriele.pallino.data.sid
import com.gabriele.pallino.data.tid
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.inDays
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
        // a "# heading" is the title wherever it is, whole: in Markdown it names the text
        assertEquals("Agenda of the residents' committee", noteTitleFrom("Wednesday, 9 pm\n\n# Agenda of the residents' committee\n- budget"))
        assertEquals("Budget", noteTitleFrom("## Notes\n# Budget #work"))
        // a title written stays
        assertEquals("Mine", buildNote(sid(0), "Mine", "Some text here and more").title)
        assertEquals("Some text here and more", buildNote(sid(0), "  ", "Some text here and more").title)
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
        val note = com.gabriele.pallino.data.Note(
            NoteId("n-1"), sid(2), "Charity dinner – menu", "- [x] Taste the starters\n- [ ] Choose the vegetarian main",
            tags = listOf("dinner", "rotaract"),
        )
        val tasks = listOf(
            com.gabriele.pallino.data.Task(tid(11), sid(2), "Choose the vegetarian main", day = inDays(1), noteId = NoteId("n-1")),
            com.gabriele.pallino.data.Task(tid(12), sid(2), "Unrelated", day = inDays(0)),
            com.gabriele.pallino.data.Task(tid(13), sid(2), "Finalize the menu", day = inDays(0), noteId = NoteId("n-1")),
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
        val note = com.gabriele.pallino.data.Note(
            NoteId("n-2"), sid(0), "Thesis ideas", "- Privacy ==trade-offs==\n- [ ] Ask _Rossi_ about **datasets**, *soon*\nsnake_case stays",
            tags = listOf("thesis"),
        )
        val md = noteMarkdown(note)
        // the text alone: the note's name is its file's, never a heading over the text
        assertEquals("- Privacy trade-offs\n- [ ] Ask Rossi about **datasets**, *soon*\nsnake_case stays\n", md)
        assertFalse("---" in md)
        // read back from its file, it takes the name again
        val back = parseNoteMarkdown(md, "Thesis ideas")
        assertEquals("Thesis ideas", back.title)
        assertTrue(back.tags.isEmpty())
    }

    @Test
    fun markdownIsTheTextAlone() {
        fun note(title: String, body: String) = com.gabriele.pallino.data.Note(NoteId("n-5"), sid(0), title, body)
        // a name given apart is the file's, not a heading: the text as it is
        assertEquals("# Agenda\n\n- budget\n", noteMarkdown(note("Meeting", "# Agenda\n\n- budget")))
        assertEquals("Monday\n\n# Agenda\n", noteMarkdown(note("Meeting", "Monday\n\n# Agenda")))
        assertEquals("- budget\n", noteMarkdown(note("Meeting", "- budget")))
        // a name taken from the text: the text as it is
        assertEquals("# Agenda\n- budget\n", noteMarkdown(note("Agenda", "# Agenda\n- budget")))
        val words = note("Ideas for the charity…", "Ideas for the charity dinner menu\n- risotto")
        assertEquals("Ideas for the charity dinner menu\n- risotto\n", noteMarkdown(words))
        // read back from its file, it takes that title again, which follows the text
        val back = parseNoteMarkdown(noteMarkdown(words), "Ideas for the charity")
        assertEquals("Ideas for the charity…", back.title)
        assertEquals(words.body, back.body)
        // a file named otherwise keeps its name as the title
        assertEquals("Menu", parseNoteMarkdown("Risotto\n", "Menu").title)
        // a list has its title over its items, when it was written apart; one taken from them isn't repeated
        fun list(title: String) = note(title, "- [ ] milk\n- [ ] eggs").copy(type = com.gabriele.pallino.data.NoteType.List)
        assertEquals("# Groceries\n\n- [ ] milk\n- [ ] eggs\n", noteMarkdown(list("Groceries")))
        assertEquals("- [ ] milk\n- [ ] eggs\n", noteMarkdown(list("milk, eggs")))
    }

    @Test
    fun aListKeepsItsTypeInThePallinoFile() {
        val list = com.gabriele.pallino.data.Note(NoteId("n-4"), sid(0), "Shopping", "- milk\n- bread", type = com.gabriele.pallino.data.NoteType.List)
        val file = notePallino(list, emptyList())
        assertTrue(file.contains("Type: list"))
        assertEquals(com.gabriele.pallino.data.NoteType.List, parseNoteMarkdown(file).type)
        // a text note writes no type, and a file without one is text
        val text = notePallino(list.copy(type = com.gabriele.pallino.data.NoteType.Note), emptyList())
        assertFalse(text.contains("Type:"))
        assertEquals(com.gabriele.pallino.data.NoteType.Note, parseNoteMarkdown(text).type)
    }

    @Test
    fun pallinoKeepsEverything() {
        val note = com.gabriele.pallino.data.Note(NoteId("n-3"), sid(0), "Reading", "Read _this_ and ==that==", tags = listOf("thesis"))
        val tasks = listOf(com.gabriele.pallino.data.Task(tid(1), sid(0), "Order the books", noteId = NoteId("n-3")))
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
    fun aNotesTagsAreTheOnesWritten() {
        // the ones it had and still has written keep their place, then the new ones, three at most
        assertEquals(listOf("research", "thesis", "draft"), writtenTags(listOf("research"), "Thesis #thesis", "Ideas #draft #research #late"))
        // one taken out of the text leaves
        assertEquals(listOf("thesis"), writtenTags(listOf("research", "thesis"), "", "about #thesis"))
        // one that can't be written as a #tag stays
        assertEquals(listOf("two words", "x"), writtenTags(listOf("two words"), "", "#x"))
    }

    @Test
    fun tagsKeptApartAreWrittenBack() {
        val note = com.gabriele.pallino.data.Note(NoteId("n"), sid(0), "Thesis", "Ideas about #Thesis", tags = listOf("thesis", "research", "two words"))
        // the ones not written yet, on a last line; one already written isn't repeated, one that can't be written stays apart
        assertEquals(note.copy(body = "Ideas about #Thesis\n\n#research"), withTagsWritten(note))
        assertEquals("#thesis #research", withTagsWritten(note.copy(body = "")).body)
        // a list: at the end of its title, not as one more item
        val list = note.copy(title = "Shopping", body = "- [ ] milk", type = com.gabriele.pallino.data.NoteType.List)
        assertEquals(list.copy(title = "Shopping #thesis #research"), withTagsWritten(list))
        // all written: the same note
        val written = withTagsWritten(note)
        assertEquals(written, withTagsWritten(written))
    }

    @Test
    fun stripTagsMovesThemOut() {
        assertEquals("Call the caterer\n\nBudget: 30€", stripTags("Call the caterer #dinner\n\n#rotaract #club\nBudget: 30€"))
    }

    @Test
    fun listItemsKeepTheirTickAndLevel() {
        val items = listItems("- [ ] milk\n  - [x] skimmed\n- [ ] bread\n\n    - [ ] rye")
        assertEquals(listOf("milk", "skimmed", "bread", "rye"), items.map { it.text })
        assertEquals(listOf(false, true, false, false), items.map { it.done })
        // one level only: deeper is still one step in
        assertEquals(listOf(0, 1, 0, 1), items.map { it.level })
        // the first item can't be under anything
        assertEquals(0, listItems("  - milk").single().level)
    }

    @Test
    fun aListIsWrittenInItsStyle() {
        val items = listOf(ListItem("milk"), ListItem("skimmed", done = true, level = 1), ListItem("  "), ListItem("bread"))
        assertEquals("- [ ] milk\n  - [x] skimmed\n- [ ] bread", listBody(items, ListStyle.Checks))
        assertEquals("- milk\n  - skimmed\n- bread", listBody(items, ListStyle.Bullets))
        // and read back
        assertEquals(ListStyle.Checks, listStyle("- [ ] milk\n- bread"))
        assertEquals(ListStyle.Bullets, listStyle("- milk\n  - skimmed"))
        assertEquals(ListStyle.Checks, listStyle(""))
        assertEquals(listOf("milk", "skimmed", "bread"), listItems(listBody(items, ListStyle.Bullets)).map { it.text })
    }

    @Test
    fun aNumberedListCountsEachLevel() {
        val items = listOf(ListItem("milk"), ListItem("skimmed", level = 1), ListItem("whole", level = 1), ListItem("bread"), ListItem("rye", level = 1))
        val body = listBody(items, ListStyle.Numbers)
        // three spaces under a number, as Markdown has it
        assertEquals("1. milk\n   1. skimmed\n   2. whole\n2. bread\n   1. rye", body)
        assertEquals(ListStyle.Numbers, listStyle(body))
        assertEquals(items, listItems(body))
        assertEquals(listOf(1, 1, 2, 2, 1), listNumbers(listOf(0, 1, 1, 0, 1)))
    }

    @Test
    fun aListWithoutTitleTakesItsTopItems() {
        assertEquals("milk, bread, eggs", listTitleFrom("- [ ] milk\n  - [ ] skimmed\n- [x] **bread**\n- [ ] eggs #shop"))
        assertEquals("milk, bread, eggs, flour…", listTitleFrom("- milk\n- bread\n- eggs\n- flour\n- sugar"))
        assertEquals("New list", listTitleFrom("- #shop"))
        assertEquals("milk, bread", buildNote(sid(0), "", "- milk\n- bread", com.gabriele.pallino.data.NoteType.List).title)
        // a text note made of the same lines takes its first line
        assertEquals("milk", buildNote(sid(0), "", "- milk\n- bread").title)
    }

    @Test
    fun savingKeepsTheIndentAndDropsItemsThatWereOnlyTags() {
        assertEquals("- [ ] milk\n  - [ ] skimmed\n- bread", stripTags("- [ ] milk #shop\n  - [ ] skimmed\n- [ ] #groceries\n- bread\n- #more"))
        assertEquals("- milk\n  - skimmed", stripProjects("- milk &home\n  - skimmed"))
        // an empty to-do written as such stays
        assertEquals("- [ ] milk\n- [ ]", stripTags("- [ ] milk\n- [ ]"))
    }

    @Test
    fun tickedItemsSinkWithTheirSubItems() {
        val list = "- [x] milk\n  - [ ] skimmed\n- [ ] bread\n  - [x] rye\n  - [ ] white\n- [ ] eggs"
        // open groups first; a ticked item takes its sub-items down; inside a group, ticked sub-items go last
        assertEquals("- [ ] bread\n  - [ ] white\n  - [x] rye\n- [ ] eggs\n- [x] milk\n  - [ ] skimmed", sinkDone(list))
        // Clear done: a ticked item goes with its sub-items, a ticked sub-item alone
        assertEquals("- [ ] bread\n  - [ ] white\n- [ ] eggs", clearDone(list))
        assertEquals("", clearDone("- [x] milk"))
    }

    @Test
    fun aToDoUnderAnotherInATextNoteIsProposedAsItsSubtask() {
        val note = com.gabriele.pallino.data.Note(NoteId("n-5"), sid(0), "Move", "Boxes\n- [ ] Buy boxes\n  - [ ] Tape too\nJust a thought")
        val p = extractTasks(note, emptyList())
        assertEquals(listOf("Buy boxes", "Tape too"), p.map { it.task.title })
        assertEquals(listOf(null, 0), p.map { it.parent })
    }

    @Test
    fun oldLinkMarkersAreRemoved() {
        assertEquals("- [ ] Call ^ them\n- [x] Done", stripLinkMarkers("- [ ] Call ^ them ^12\n- [x] Done ^3"))
    }
}
