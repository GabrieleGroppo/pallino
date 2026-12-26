package me.pallino.logic.notes

import me.pallino.data.Note

/**
 * A note as an HTML page to print (the system's print, which saves a PDF too): its blocks as the note draws them, in
 * the typeface of the page and black on white. Pictures are img/<file>: the page is loaded with the app's files as its
 * base.
 */
fun noteHtml(note: Note): String = buildString {
    val text = note.body
    val refs = noteReferences(text)
    append("<!DOCTYPE html><html><head><meta charset=\"utf-8\"><title>").append(esc(note.title)).append("</title><style>")
    append(STYLE)
    append("</style></head><body>")
    // no title over a note's text, as on its page: its name is the document's (the PDF's file)
    parseBlocks(text).forEach { b -> appendBlock(b, refs) }
    append("</body></html>")
}

private fun StringBuilder.appendBlock(b: Block, refs: References) {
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
        BlockKind.Quote -> append("<blockquote><p>").append(inline(b.text).replace("\n", "<br>")).append("</p></blockquote>")
        BlockKind.Code -> append("<pre><code>").append(esc(b.text)).append("</code></pre>")
        BlockKind.Rule -> append("<hr>")
        BlockKind.Image -> {
            append("<figure><img src=\"").append(esc(b.marker)).append("\" alt=\"").append(esc(b.text)).append("\"")
            if (b.width < 100) append(" style=\"width:").append(b.width).append("%\"")
            append(">")
            if (b.text.isNotBlank()) append("<figcaption>").append(esc(b.text)).append("</figcaption>")
            append("</figure>")
        }
    }
}

/** A line's words with their styles and links, as HTML. */
internal fun inlineHtml(s: String, refs: References = References.None): String = inlineSegments(s, refs).joinToString("") { seg ->
    var h = esc(seg.text)
    if (seg.code) h = "<code>$h</code>"
    if (seg.bold) h = "<b>$h</b>"
    if (seg.italic) h = "<i>$h</i>"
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
pre { background: #f4f4f4; padding: 8pt; white-space: pre-wrap; font-size: 10pt; }
code { font-family: monospace; background: #f4f4f4; padding: 0 2pt; }
figure { margin: 8pt 0; text-align: center; page-break-inside: avoid; }
figure img { max-width: 100%; max-height: 20cm; }
figcaption { font-size: 10pt; color: #444; margin-top: 3pt; }
hr { border: none; border-top: 1px solid #bbb; }
a { color: #0645ad; }
"""
