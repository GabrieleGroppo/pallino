package com.gabriele.pallino.ui.bookmarks

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.gabriele.pallino.data.Space
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class ShareBookmarkScreenTest {
    @get:Rule val rule = createComposeRule()

    @Test fun spaceSelectionAndSaveStayAvailableWhilePreviewLoads() {
        val personal = Space("Personal")
        val work = Space("Work")
        var state by mutableStateOf(ShareBookmarkUiState(isLoading = false, spaces = listOf(personal, work),
            spaceId = personal.id, url = "https://example.org", loadingPreview = true))
        var saved = false
        var cancelled = false
        rule.setContent {
            ShareBookmarkScreen(state, { action ->
                when (action) {
                    is ShareBookmarkAction.SpacePicked -> state = state.copy(spaceId = action.id)
                    ShareBookmarkAction.Save -> { saved = true; state = state.copy(saving = true) }
                    else -> Unit
                }
            }, { cancelled = true })
        }
        // the space's pill goes on to the next
        rule.onNodeWithContentDescription("Switch space. Current: Personal").performClick()
        rule.onNodeWithText("Save to Work").assertIsEnabled().performClick()
        assertTrue(saved)
        rule.onNodeWithText("Saving…").assertIsNotEnabled()
        rule.onNodeWithContentDescription("Cancel").assertIsNotEnabled()
        assertFalse(cancelled)
    }
}
