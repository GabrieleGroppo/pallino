package me.pallino.ui.capture

import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import me.pallino.data.Note
import me.pallino.data.NoteId
import me.pallino.data.TestData
import me.pallino.logic.notes.taskRefs
import me.pallino.ui.CaptureScreen
import me.pallino.ui.Toaster
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** New task, from a note: Add writes it in the note's space and project, and nowhere else. The web's locked Add. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class NoteTaskScreenTest {
    @get:Rule val rule = createComposeRule()
    private val data = TestData()
    private val space = data.store.spaces.first()
    private val project = data.store.addProject(space.id, "Thesis")
    private val state = CaptureState()

    private fun named(name: String) = rule.onAllNodesWithContentDescription(name).fetchSemanticsNodes().size

    @Test fun aNotesTaskStaysInTheNotesSpaceAndProject() {
        data.store.addSpace("Work", 1)
        data.store.addProject(space.id, "House")
        val note = data.store.addNote(Note(NoteId.new(), space.id, "Plan", "Before\n", projectId = project.id))
        state.forNote = NoteTarget(note.id, 7)
        state.projectId = project.id
        rule.setContent { CaptureScreen(data, state, Toaster()) }
        rule.waitForIdle()
        assertEquals("a task, no note", 0, named("Note"))

        // the space only says which it is
        rule.onNodeWithContentDescription("Switch space. Current: ${space.name}").performClick()
        rule.waitForIdle()
        assertEquals(0, rule.onAllNodes(androidx.compose.ui.test.hasText("Work")).fetchSemanticsNodes().size)

        // an &project written in it is no other project's
        rule.onNode(hasSetTextAction()).performTextInput("Call Ada &House")
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Add task").performClick()
        rule.waitUntil(5_000) { data.store.tasks.isNotEmpty() }
        val task = data.store.tasks.single()
        assertEquals(space.id to project.id, task.space to task.projectId)
        rule.waitUntil(5_000) { taskRefs(data.store.note(note.id)!!.body).isNotEmpty() }
        assertEquals(task.id, taskRefs(data.store.note(note.id)!!.body).single().id)
        assertTrue(data.store.projects.map { it.name }.containsAll(listOf("Thesis", "House")))
    }

    @Test fun withoutANoteTheSpacesAreThereToPick() {
        rule.setContent { CaptureScreen(data, state, Toaster()) }
        rule.waitForIdle()
        assertEquals(1, named("Note"))
    }
}
