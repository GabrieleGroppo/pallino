package com.gabriele.pallino.logic.bookmarks

import com.gabriele.pallino.data.*
import com.gabriele.pallino.data.bookmarks.BookmarkPreview
import com.gabriele.pallino.logic.*
import org.junit.Assert.*
import org.junit.Test

class BookmarkMarkdownTest {
    private val page = BookmarkPreview("https://example.org/page?a=1&b=_two_&q===3==#part", "A [guide] *for* you", "Words & details", "https://example.org/_photo_.jpg")
    private val personal = "## My notes\n- [ ] Read this\n\n\n  - A nested item\n#reading"

    @Test fun markdownPreservesMetadataAndPersonalNotes() {
        val body = BookmarkMarkdown.write(page, personal)
        assertEquals(page, BookmarkMarkdown.read(body))
        assertEquals(personal, BookmarkMarkdown.notes(body))
        // the site's paragraph (three lines), a blank line, then the notes
        assertEquals(4, BookmarkMarkdown.notesLine(body))
        assertEquals("- [ ] Read this", body.lines()[BookmarkMarkdown.notesLine(body) + 1])
        val updated = BookmarkMarkdown.withNotes(body, personal + "\nDone")
        assertEquals(page, BookmarkMarkdown.read(updated))
        assertEquals(personal + "\nDone", BookmarkMarkdown.notes(updated))
        assertEquals(page.title, autoTitle(NoteType.Bookmark, body))
    }

    @Test fun aQuoteTheNotesStartWithStaysTheUsers() {
        // a site with no description: the notes' first quote isn't taken for one
        val noDescription = page.copy(description = "")
        val notes = "> Worth it #reading\n- [ ] Book it by friday"
        val body = BookmarkMarkdown.write(noDescription, notes)
        assertEquals(noDescription, BookmarkMarkdown.read(body))
        assertEquals(notes, BookmarkMarkdown.notes(body))
        assertEquals(listOf("reading"), Note(NoteId("b"), SpaceId("s"), page.title, body, type = NoteType.Bookmark).filterTags())
        // nor with neither picture nor description
        val bare = page.copy(description = "", imageUrl = null)
        assertEquals(notes, BookmarkMarkdown.notes(BookmarkMarkdown.write(bare, notes)))
        assertEquals("", BookmarkMarkdown.read(BookmarkMarkdown.write(bare, notes))!!.description)
    }

    @Test fun whatTheSiteWritesIsNeitherTagNorProjectNorStyle() {
        val site = page.copy(title = "Issue #12 & more", description = "Learn #kotlin with &team, ==now== ~~old~~ | [!NOTE]")
        val body = BookmarkMarkdown.write(site, "Mine #reading")
        assertEquals(site, BookmarkMarkdown.read(body))
        assertEquals(listOf("reading"), noteTags(body))
        assertNull(noteProjectToken(body))
        // the notes can start right under the site's paragraph, and keep their lines
        val under = body.replace("\n\nMine", "\nMine")
        assertEquals("Mine #reading", BookmarkMarkdown.notes(under))
        assertEquals(3, BookmarkMarkdown.notesLine(under))
        assertEquals(site, BookmarkMarkdown.read(under))
    }

    @Test fun notesAreReplacedAfterTheSitesParagraph() {
        val body = BookmarkMarkdown.write(page)
        assertEquals("", BookmarkMarkdown.notes(body))
        assertEquals(body + "\n\nNew", BookmarkMarkdown.withNotes(body, "New"))
        assertEquals(body, BookmarkMarkdown.withNotes(body + "\n\nOld", ""))
        assertEquals(body + "\n\n\nSpaced", BookmarkMarkdown.withNotes(body, "\nSpaced"))
        assertEquals("\nSpaced", BookmarkMarkdown.notes(body + "\n\n\nSpaced"))
        assertEquals(0, BookmarkMarkdown.notesOffset("Just a note"))
    }

    @Test fun urlsAndMissingMetadataHaveUsefulFallbacks() {
        assertEquals("https://example.org/path", BookmarkMarkdown.url(" example.org/path "))
        // without its scheme an address has a dot in its name; with it, any name
        assertNull(BookmarkMarkdown.url("goo"))
        assertEquals("http://intranet/a", BookmarkMarkdown.url("http://intranet/a"))
        assertTrue(BookmarkMarkdown.looksComplete("https://example.org/a"))
        assertTrue(BookmarkMarkdown.looksComplete("http://192.168.1.10/"))
        listOf("https://goo", "https://example.c", "https://example.", "not a url").forEach { assertFalse(it, BookmarkMarkdown.looksComplete(it)) }
        listOf("", "not a link", "javascript:alert(1)", "file:///etc/passwd", "https://user:password@example.org", "https://").forEach {
            assertNull(it, BookmarkMarkdown.url(it))
        }
        val minimal = page.copy(description = "", imageUrl = null)
        assertEquals(minimal, BookmarkMarkdown.read(BookmarkMarkdown.write(minimal)))
        assertEquals("", BookmarkMarkdown.notes(BookmarkMarkdown.write(minimal)))
        assertEquals("A new thought", BookmarkMarkdown.notes(BookmarkMarkdown.withNotes(BookmarkMarkdown.write(minimal), "A new thought")))
        assertNull(BookmarkMarkdown.read("[Ordinary link](https://example.org)"))
    }

    @Test fun bothFileFormatsAndZipKeepTheBookmark() {
        val note = Note(NoteId("b"), SpaceId("s"), "My saved page", BookmarkMarkdown.write(page, personal), type = NoteType.Bookmark)
        // the .pallino file keeps the name; plain Markdown is the text alone, so the bookmark is named after its page
        listOf(noteMarkdown(note) to page.title, notePallino(note, emptyList()) to note.title).forEach { (file, name) ->
            val restored = parseNoteMarkdown(file)
            assertEquals(NoteType.Bookmark, restored.type)
            assertEquals(name, restored.title)
            assertEquals(note.body, restored.body)
        }
        val restored = notesFromZip(notesZip(listOf(note), emptyList())).single()
        assertEquals(NoteType.Bookmark, restored.type)
        assertEquals(note.body, restored.body)
    }

    @Test fun bookmarksHaveTheirOwnFilterAlongsideTextAndLists() {
        val note = Note(NoteId("b"), SpaceId("s"), "Saved", BookmarkMarkdown.write(page), type = NoteType.Bookmark)
        assertTrue(NoteFilters().matches(note))
        assertTrue(NoteFilters(kind = NoteKind.Bookmarks).matches(note))
        assertFalse(NoteFilters(kind = NoteKind.Lists).matches(note))
        assertFalse(NoteFilters(kind = NoteKind.Text).matches(note))
        assertFalse(NoteFilters(kind = NoteKind.Bookmarks).matches(note.copy(type = NoteType.Note)))
    }
}
