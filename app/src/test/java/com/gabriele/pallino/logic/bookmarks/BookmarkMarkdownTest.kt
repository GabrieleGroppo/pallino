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
        assertEquals(6, body.take(BookmarkMarkdown.notesOffset(body)).count { it == '\n' })
        val updated = BookmarkMarkdown.withNotes(body, personal + "\nDone")
        assertEquals(page, BookmarkMarkdown.read(updated))
        assertEquals(personal + "\nDone", BookmarkMarkdown.notes(updated))
        assertEquals(page.title, autoTitle(NoteType.Bookmark, body))
    }

    @Test fun urlsAndMissingMetadataHaveUsefulFallbacks() {
        assertEquals("https://example.org/path", BookmarkMarkdown.url(" example.org/path "))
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
        listOf(noteMarkdown(note), notePallino(note, emptyList())).forEach { file ->
            val restored = parseNoteMarkdown(file)
            assertEquals(NoteType.Bookmark, restored.type)
            assertEquals(note.title, restored.title)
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
