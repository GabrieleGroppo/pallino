package com.gabriele.pallino.ui

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.gabriele.pallino.data.*
import com.gabriele.pallino.data.bookmarks.BookmarkPreview
import com.gabriele.pallino.logic.bookmarks.BookmarkMarkdown
import com.gabriele.pallino.ui.capture.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class BookmarkScreenTest {
    @get:Rule val rule = createComposeRule()

    @Test fun addSavesTheWebPreviewAndPersonalMarkdownAsABookmark() {
        val space = Space("Personal")
        val page = BookmarkPreview("https://example.org/article", "An article", "Description from the web")
        val state = CaptureState().apply { isNote = true; isBookmark = true }
        var saved: Note? = null
        rule.setContent {
            com.gabriele.pallino.ui.capture.CaptureScreen(
                CaptureUiState(isLoading = false, space = space, spaces = listOf(space), bookmarkUrl = page.url, bookmarkPreview = page),
                { if (it is CaptureAction.NoteWritten) saved = it.note }, state, Toaster(), {}, {},
            )
        }
        rule.onNodeWithContentDescription("Bookmark URL").performTextReplacement(page.url)
        rule.onNodeWithText(page.description).assertExists()
        rule.onNodeWithContentDescription("Bookmark notes").performTextReplacement("#reading\n- [ ] Read it")
        rule.onNodeWithContentDescription("Save bookmark").performTouchInput { click() }
        rule.runOnIdle {
            assertEquals(NoteType.Bookmark, saved!!.type)
            assertEquals(page.title, saved!!.title)
            assertEquals(page, BookmarkMarkdown.read(saved!!.body))
            assertEquals("#reading\n- [ ] Read it", BookmarkMarkdown.notes(saved!!.body))
            assertEquals("", state.bookmarkUrl.text)
        }
    }

    @Test fun aSavedBookmarkShowsItsLinkAndAllowsEditingMarkdown() {
        val data = TestData()
        val page = BookmarkPreview("https://example.org/article", "Saved article", "The description")
        val note = data.store.addNote(Note(NoteId.new(), data.store.spaces.first().id, page.title,
            BookmarkMarkdown.write(page, "- [ ] Read it"), type = NoteType.Bookmark))
        rule.setContent { NoteDetailScreen(data, note.id, Toaster(), onBack = {}) }
        rule.onNodeWithContentDescription("Bookmark").assertExists()
        rule.onNodeWithText("Open website").assertExists()
        rule.onNodeWithText("The description").assertExists()
        rule.onNodeWithContentDescription("Mark as done: Read it").performClick()
        rule.runOnIdle { assertTrue(data.store.note(note.id)!!.body.contains("- [x] Read it")) }
        rule.onNodeWithContentDescription("Edit").performClick()
        rule.onNodeWithContentDescription("Note Markdown").assertTextContains("\"bookmark\"", substring = true)
    }
}
