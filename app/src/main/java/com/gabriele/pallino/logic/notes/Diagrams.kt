package com.gabriele.pallino.logic.notes

/**
 * Diagrams in a note: a code block whose language is "mermaid" (```` ```mermaid ````), as on GitHub, GitLab and
 * Obsidian. The text stays as it is written (export, sync, search); the preview, the cards and the print draw it.
 * docs/DIAGRAMS.md has the contract.
 */
const val DIAGRAM_LANGUAGE = "mermaid"

/** Past this many characters a diagram isn't drawn, and shows as code: the same limit as Mermaid's maxTextSize. */
const val DIAGRAM_MAX_CHARS = 20_000

/** Whether this block is a diagram to draw: a code block in [DIAGRAM_LANGUAGE], in any case ("```Mermaid"). */
val Block.isDiagram: Boolean
    get() = kind == BlockKind.Code && marker.equals(DIAGRAM_LANGUAGE, ignoreCase = true)

/** Whether [source] is worth handing to the engine: something written, within [DIAGRAM_MAX_CHARS]. */
fun diagramFits(source: String): Boolean = source.isNotBlank() && source.length <= DIAGRAM_MAX_CHARS

/** The diagrams of [body], in order and each once, that can be drawn: what a print draws before it starts. */
fun diagramSources(body: String): List<String> =
    if (DIAGRAM_LANGUAGE !in body.lowercase()) emptyList()
    else parseBlocks(body).filter { it.isDiagram && diagramFits(it.text) }.map { it.text }.distinct()

/**
 * What kind of diagram [source] is, from its first word ("flowchart", "sequenceDiagram", "pie"…), for what is said of
 * it to a screen reader; lines of front matter (---) and comments (%%) are skipped.
 */
fun diagramKind(source: String): String {
    var inFrontMatter = false
    for (raw in source.lineSequence()) {
        val line = raw.trim()
        if (line == "---") {
            inFrontMatter = !inFrontMatter
            continue
        }
        if (inFrontMatter || line.isEmpty() || line.startsWith("%%")) continue
        return line.takeWhile { !it.isWhitespace() && it != ':' && it != '{' }.ifEmpty { "diagram" }
    }
    return "diagram"
}
