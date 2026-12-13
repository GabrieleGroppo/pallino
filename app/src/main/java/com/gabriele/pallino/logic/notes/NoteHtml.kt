package com.gabriele.pallino.logic.notes

import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.NoteType
import com.gabriele.pallino.data.diagrams.DiagramResult
import com.gabriele.pallino.logic.bookmarks.BookmarkMarkdown

/**
 * A note as an HTML page to print (the system's print, which saves a PDF too): a list's title, then its blocks as the
 * preview draws them, in the typeface of the page and black on white. Pictures are img/<file> next to the page, so the
 * page is loaded with the app's files as its base. A formula is its LaTeX, in a box of its own: the engine that draws
 * them on the screen doesn't write HTML. A diagram is its picture from [diagrams] (by its text, drawn for a print
 * beforehand, as the page runs no script), else its code.
 */
fun noteHtml(note: Note, diagrams: Map<String, DiagramResult.Drawn> = emptyMap()): String = buildString {
    val text = if (note.type == NoteType.Bookmark && BookmarkMarkdown.read(note.body) != null) {
        val page = BookmarkMarkdown.read(note.body)!!
        "[${page.title}](<${page.url}>)\n\n${page.description}\n\n" + BookmarkMarkdown.notes(note.body)
    } else note.body
    val refs = noteReferences(text)
    append("<!DOCTYPE html><html><head><meta charset=\"utf-8\"><title>").append(esc(note.title)).append("</title><style>")
    append(STYLE)
    append("</style></head><body>")
    // no title over a note's text, as on its page: its name is the document's (the PDF's file). A list has its title
    if (note.type == NoteType.List) append("<h1 class=\"title\">").append(esc(note.title)).append("</h1>")
    parseBlocks(text).forEach { b -> appendBlock(b, refs, diagrams) }
    append("</body></html>")
}

private fun StringBuilder.appendBlock(b: Block, refs: References, diagrams: Map<String, DiagramResult.Drawn>) {
    fun inline(s: String) = inlineHtml(s, refs)
    val indent = if (b.level > 0) " style=\"margin-left:${b.level * 1.4}em\"" else ""
    when (b.kind) {
        BlockKind.H1 -> append("<h1>").append(inline(b.text)).append("</h1>")
        BlockKind.H2 -> append("<h2>").append(inline(b.text)).append("</h2>")
        BlockKind.H3 -> append("<h3>").append(inline(b.text)).append("</h3>")
        BlockKind.Paragraph -> append("<p>").append(inline(b.text).replace("\n", "<br>")).append("</p>")
        BlockKind.Task -> append("<p class=\"item\">☐ ").append(inline(b.text)).append("</p>")
        BlockKind.Todo -> append("<p class=\"item\"$indent>").append(if (b.done) "☑ <s>" else "☐ ").append(inline(b.text)).append(if (b.done) "</s>" else "").append("</p>")
        BlockKind.Bullet -> append("<p class=\"item\"$indent>• ").append(inline(b.text)).append("</p>")
        BlockKind.Numbered -> append("<p class=\"item\"$indent>").append(esc(b.marker)).append(" ").append(inline(b.text)).append("</p>")
        BlockKind.Quote -> {
            val callout = b.callout
            append(if (callout != null) "<blockquote class=\"callout\">" else "<blockquote>")
            if (callout != null) {
                val title = callout.title.ifBlank { callout.kind.lowercase().replaceFirstChar { it.uppercase() } }
                append("<p><b>").append(inline(title)).append("</b></p>")
            }
            append("<p>").append(inline(b.text).replace("\n", "<br>")).append("</p></blockquote>")
        }
        BlockKind.Code -> {
            val diagram = if (b.isDiagram) diagrams[b.text] else null
            if (diagram != null) {
                append("<figure class=\"diagram\"><img src=\"").append(esc("file://" + diagram.file.absolutePath))
                append("\" style=\"width:").append(diagram.width).append("px\" alt=\"").append(esc("Diagram: " + diagramKind(b.text))).append("\"></figure>")
            } else append("<pre><code>").append(esc(b.text)).append("</code></pre>")
        }
        BlockKind.Math -> append("<pre class=\"math\">").append(esc(b.text)).append("</pre>")
        BlockKind.Rule -> append("<hr>")
        BlockKind.Table -> b.table?.let { t ->
            fun align(i: Int) = when (t.aligns.getOrNull(i)) {
                ColumnAlign.Center -> " style=\"text-align:center\""
                ColumnAlign.End -> " style=\"text-align:right\""
                else -> ""
            }
            append("<table><tr>")
            t.header.forEachIndexed { i, c -> append("<th${align(i)}>").append(inline(c)).append("</th>") }
            append("</tr>")
            t.rows.forEach { row ->
                append("<tr>")
                row.forEachIndexed { i, c -> append("<td${align(i)}>").append(inline(c)).append("</td>") }
                append("</tr>")
            }
            append("</table>")
        }
        BlockKind.Image -> {
            append("<figure><img src=\"").append(esc(b.marker)).append("\" alt=\"").append(esc(b.text)).append("\">")
            if (b.text.isNotBlank()) append("<figcaption>").append(esc(b.text)).append("</figcaption>")
            append("</figure>")
        }
    }
}

/** A line's words with their styles, links and formulas, as HTML. */
internal fun inlineHtml(s: String, refs: References = References.None): String = inlineSegments(s, refs).joinToString("") { seg ->
    var h = esc(seg.text)
    if (seg.math) h = "<code class=\"math\">$h</code>" else if (seg.code) h = "<code>$h</code>"
    if (seg.bold) h = "<b>$h</b>"
    if (seg.italic) h = "<i>$h</i>"
    if (seg.underline) h = "<u>$h</u>"
    if (seg.strike) h = "<s>$h</s>"
    if (seg.highlight) h = "<mark>$h</mark>"
    seg.link?.let { h = "<a href=\"${esc(it)}\">$h</a>" }
    h
}

private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

private const val STYLE = """
@page { margin: 18mm 16mm; }
body { font-family: sans-serif; font-size: 12pt; line-height: 1.45; color: #111; margin: 0; }
h1.title { font-size: 22pt; margin: 0 0 14pt; }
h1 { font-size: 18pt; } h2 { font-size: 15pt; } h3 { font-size: 13pt; }
p { margin: 0 0 6pt; } p.item { margin: 0 0 3pt; }
blockquote { margin: 6pt 0; padding: 2pt 10pt; border-left: 3pt solid #999; color: #333; }
blockquote.callout { background: #f2f2f2; border-left-color: #555; }
pre { background: #f4f4f4; padding: 8pt; white-space: pre-wrap; font-size: 10pt; }
pre.math { text-align: center; background: none; }
code { font-family: monospace; background: #f4f4f4; padding: 0 2pt; }
code.math { background: none; font-style: italic; }
mark { background: #fff3a0; }
table { border-collapse: collapse; margin: 6pt 0; }
th, td { border-bottom: 1px solid #ccc; padding: 3pt 8pt; text-align: left; }
th { background: #eee; }
figure { margin: 8pt 0; text-align: center; page-break-inside: avoid; }
figure img { max-width: 100%; max-height: 20cm; }
figure.diagram img { height: auto; object-fit: contain; }
figcaption { font-size: 10pt; color: #444; margin-top: 3pt; }
hr { border: none; border-top: 1px solid #bbb; }
a { color: #0645ad; }
"""
