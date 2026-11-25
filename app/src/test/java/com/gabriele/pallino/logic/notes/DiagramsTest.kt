package com.gabriele.pallino.logic.notes

import com.gabriele.pallino.logic.noteTags
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which code blocks are diagrams, and what the rest of the app makes of their text (docs/DIAGRAMS.md). */
class DiagramsTest {
    private fun only(text: String) = parseBlocks(text).single()

    @Test
    fun aMermaidCodeBlockIsADiagramInAnyCase() {
        val d = only("```mermaid\nflowchart TD\n  A --> B\n```")
        assertTrue(d.isDiagram)
        assertEquals("flowchart TD\n  A --> B", d.text)
        assertTrue(only("~~~Mermaid\npie\n~~~").isDiagram)
        assertTrue(only("````MERMAID title\nsequenceDiagram\n````").isDiagram)
    }

    @Test
    fun otherCodeFormulasAndAFenceNotClosedAreNot() {
        assertFalse(only("```kotlin\nval a = 1\n```").isDiagram)
        assertFalse(only("```\nflowchart TD\n```").isDiagram)
        assertFalse(only("```mermaidx\ngraph\n```").isDiagram)
        assertFalse(only("$$\nx^2\n$$").isDiagram)
        // while it is being written it is text, as any code block
        assertTrue(parseBlocks("```mermaid\nflowchart TD").none { it.isDiagram })
    }

    @Test
    fun whatIsInADiagramIsNeitherTagsNorToDos() {
        val note = "Plan #work\n```mermaid\nflowchart TD\n  A[#idea] --> B[- [ ] done?]\n```"
        assertEquals(listOf("work"), noteTags(note))
        assertEquals(listOf(BlockKind.Paragraph, BlockKind.Code), parseBlocks(note).map { it.kind })
    }

    @Test
    fun theSourcesToDrawAreEachOnceAndNotTooLong() {
        val flow = "flowchart TD\n  A --> B"
        val long = "graph TD\n" + "A-->B\n".repeat(DIAGRAM_MAX_CHARS / 6 + 1)
        val body = "```mermaid\n$flow\n```\ntext\n```mermaid\n$flow\n```\n```mermaid\n$long\n```\n```mermaid\n```\n```js\nx\n```"
        assertEquals(listOf(flow), diagramSources(body))
        assertEquals(emptyList<String>(), diagramSources("no diagrams here"))
        assertFalse(diagramFits(" \n "))
        assertTrue(diagramFits(flow))
    }

    @Test
    fun theKindIsTheFirstWordAfterFrontMatterAndComments() {
        assertEquals("flowchart", diagramKind("flowchart LR\n A-->B"))
        assertEquals("sequenceDiagram", diagramKind("%% who talks\n\nsequenceDiagram\n Alice->>Bob: hi"))
        assertEquals("pie", diagramKind("---\ntitle: Pets\n---\npie title Pets"))
        assertEquals("erDiagram", diagramKind("erDiagram\n CUSTOMER ||--o{ ORDER : places"))
        assertEquals("diagram", diagramKind(" \n%% nothing"))
    }
}
