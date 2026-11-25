package com.gabriele.pallino.ui.notes

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import com.gabriele.pallino.data.diagrams.DiagramLook
import com.gabriele.pallino.data.diagrams.DiagramRenderer
import com.gabriele.pallino.data.diagrams.DiagramResult
import com.gabriele.pallino.ui.theme.NeutralHeader
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A ```mermaid block in the preview: its picture once drawn, its code until then or when it can't be. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h900dp")
class NoteDiagramsTest {
    @get:Rule val rule = createComposeRule()
    @get:Rule val folder = TemporaryFolder()

    private val note = "Flow:\n```mermaid\nflowchart TD\n  A --> B\n```"

    /** Answers what it is given; counts what it is asked to draw, and in which colours. */
    private class FakeRenderer(private val answer: (String) -> DiagramResult) : DiagramRenderer {
        val asked = mutableListOf<Pair<String, DiagramLook>>()
        override fun known(source: String, look: DiagramLook): DiagramResult? = null
        override suspend fun draw(source: String, look: DiagramLook): DiagramResult = answer(source).also { asked += source to look }
    }

    @Test
    fun aDrawnDiagramIsAPictureSaidByItsKind() {
        val png = folder.newFile("d.png")
        val renderer = FakeRenderer { DiagramResult.Drawn(png, 200, 100) }
        rule.setContent { CompositionLocalProvider(LocalDiagrams provides renderer) { NotePreview(note, NeutralHeader) {} } }
        rule.onNodeWithContentDescription("Diagram: flowchart").assertExists()
        rule.onAllNodesWithText("A --> B", substring = true).assertCountEquals(0)
        assertEquals(listOf("flowchart TD\n  A --> B"), renderer.asked.map { it.first })
        // in the page's colours: its text and lines in the header's
        assertEquals(NeutralHeader.diagramLook(), renderer.asked.single().second)
    }

    @Test
    fun oneThatCantBeDrawnShowsItsCodeAndWhy() {
        val renderer = FakeRenderer { DiagramResult.Failed("Parse error on line 2") }
        rule.setContent { CompositionLocalProvider(LocalDiagrams provides renderer) { NotePreview(note, NeutralHeader) {} } }
        rule.onNodeWithText("flowchart TD\n  A --> B").assertExists()
        rule.onNodeWithText("Parse error on line 2").assertExists()
    }

    @Test
    fun withNothingToDrawItIsCode() {
        rule.setContent { NotePreview(note, NeutralHeader) {} }
        rule.onNodeWithText("flowchart TD\n  A --> B").assertExists()
        rule.onAllNodesWithText("```", substring = true).assertCountEquals(0)
    }
}
