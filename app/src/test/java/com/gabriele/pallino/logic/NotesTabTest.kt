package com.gabriele.pallino.logic

import org.junit.Assert.assertEquals
import org.junit.Test

class NotesTabTest {
    @Test fun notesIsShownUnlessTheBookmarksAre() {
        assertEquals(NoteKind.Bookmarks, notesTab(NoteKind.Bookmarks))
        assertEquals(NoteKind.Text, notesTab(NoteKind.Text))
        // no kind chosen (before the tabs, or a saved filter of any kind): the notes
        assertEquals(NoteKind.Text, notesTab(NoteKind.Any))
    }
}
