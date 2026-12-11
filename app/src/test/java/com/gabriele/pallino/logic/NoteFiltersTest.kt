package com.gabriele.pallino.logic

import com.gabriele.pallino.data.ProjectId
import com.gabriele.pallino.data.sid
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.NoteType
import org.junit.Assert.*
import org.junit.Test

class NoteFiltersTest {
    private val list = Note(NoteId("list"), sid(0), "Shopping", "- [ ] Milk\n- [x] Bread", pinned = true, tags = listOf("Home"), projectId = ProjectId("p"), type = NoteType.List)

    @Test fun filtersCombineAndDistinguishNotesBookmarksAndTemplates() {
        val filters = NoteFilters(NoteKind.Text, NotePin.Pinned, "p", "home", NoteContent.Open)
        // a list made when Notes had lists of their own is a text note
        assertTrue(filters.matches(list))
        assertTrue(filters.matches(list.copy(type = NoteType.Note)))
        assertFalse(filters.matches(list.copy(type = NoteType.Bookmark)))
        assertTrue(filters.copy(kind = NoteKind.Bookmarks).matches(list.copy(type = NoteType.Bookmark)))
        assertFalse(filters.matches(list.copy(pinned = false)))
        assertFalse(filters.matches(list.copy(projectId = null)))
        assertFalse(filters.matches(list.copy(tags = listOf("work"))))
        assertFalse(NoteFilters().matches(list.copy(type = NoteType.Template)))
        assertFalse(NoteFilters().any)
        assertTrue(filters.any)
    }

    @Test fun checklistFiltersDistinguishEmptyOpenAndAllChecked() {
        assertTrue(NoteContent.Checklist.matches(list))
        assertFalse(NoteContent.Done.matches(list))
        val done = list.copy(body = "- [x] Milk\n- [X] Bread")
        assertTrue(NoteContent.Done.matches(done))
        assertFalse(NoteContent.Open.matches(done))
        val bulletList = list.copy(body = "- Milk\n- Bread")
        assertTrue(NoteContent.NoChecklist.matches(bulletList))
        assertFalse(NoteContent.Done.matches(bulletList))
    }

    @Test fun noTagsAndNoProjectAreDeliberateChoicesAndInlineTagsAreFound() {
        val empty = list.copy(tags = emptyList(), projectId = null)
        assertTrue(NoteFilters(project = NO_PROJECT, tag = NO_TAG).matches(empty))
        assertFalse(NoteFilters(project = NO_PROJECT, tag = NO_TAG).matches(list))
        assertTrue(NoteFilters(tag = "work").matches(empty.copy(body = "Discuss #Work")))
    }

    @Test fun missingAndSpaceSpecificChoicesAreDiscardedButGenericOnesStay() {
        val specific = NoteFilters(kind = NoteKind.Bookmarks, project = "p", tag = "home")
        assertEquals(specific, specific.keeping(listOf("p"), listOf("Home")))
        assertEquals(NoteFilters(kind = NoteKind.Bookmarks), specific.keeping(emptyList(), emptyList()))
        assertEquals(NoteFilters(kind = NoteKind.Bookmarks), specific.forOtherSpace())
        val generic = NoteFilters(project = NO_PROJECT, tag = NO_TAG, pin = NotePin.Pinned)
        assertEquals(generic, generic.forOtherSpace())
        assertEquals(generic.copy(project = null), generic.forOtherSpace(toAll = true))
    }
}
