package com.gabriele.pallino.ui.bookmarks

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import com.gabriele.pallino.data.Project
import com.gabriele.pallino.data.ProjectId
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
        // the space's pill opens the spaces to pick from
        rule.onNodeWithContentDescription("Switch space. Current: Personal").performClick()
        rule.onNode(hasText("Work") and hasAnyAncestor(isPopup())).performClick()
        rule.onNodeWithText("Save to Work").assertIsEnabled().performClick()
        assertTrue(saved)
        rule.onNodeWithText("Saving…").assertIsNotEnabled()
        rule.onNodeWithContentDescription("Cancel").assertIsNotEnabled()
        assertFalse(cancelled)
    }

    @Test fun theProjectIsPickedFromTheSpacesOnes() {
        val work = Space("Work")
        val reading = Project(ProjectId("reading"), work.id, "Reading")
        var state by mutableStateOf(ShareBookmarkUiState(isLoading = false, spaces = listOf(work), spaceId = work.id,
            projects = listOf(reading), url = "https://example.org"))
        rule.setContent {
            ShareBookmarkScreen(state, { action ->
                if (action is ShareBookmarkAction.ProjectPicked) state = state.copy(projectId = action.id)
            }, {})
        }
        rule.onNodeWithContentDescription("Project: none. Change").performClick()
        rule.onNodeWithText("Reading").performClick()
        assertEquals(reading.id, state.projectId)
        rule.onNodeWithContentDescription("Project: Reading. Change").performClick()
        rule.onNodeWithText("No project").performClick()
        assertNull(state.projectId)
    }

    @Test fun aSpaceWithoutProjectsHasNoProjectPill() {
        rule.setContent {
            ShareBookmarkScreen(ShareBookmarkUiState(isLoading = false, spaces = listOf(Space("Work")), url = "https://example.org"), {}, {})
        }
        rule.onNodeWithContentDescription("Project", substring = true).assertDoesNotExist()
    }
}
