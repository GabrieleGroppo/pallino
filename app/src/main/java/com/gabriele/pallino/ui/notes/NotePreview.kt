package com.gabriele.pallino.ui.notes

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gabriele.pallino.logic.notes.Block
import com.gabriele.pallino.logic.notes.BlockKind
import com.gabriele.pallino.logic.notes.Callout
import com.gabriele.pallino.logic.notes.ColumnAlign
import com.gabriele.pallino.logic.notes.MarkdownTable
import com.gabriele.pallino.logic.notes.References
import com.gabriele.pallino.logic.notes.noteReferences
import com.gabriele.pallino.logic.notes.inlineSegments
import com.gabriele.pallino.logic.notes.parseBlocks
import com.gabriele.pallino.ui.AppIcons
import com.gabriele.pallino.ui.HighlightBg
import com.gabriele.pallino.ui.HighlightInk
import com.gabriele.pallino.ui.ListDot
import com.gabriele.pallino.ui.TagBg
import com.gabriele.pallino.ui.TitleRule
import com.gabriele.pallino.ui.fadeScrollEdges
import com.gabriele.pallino.ui.theme.Header

/**
 * Inline Markdown (**bold**, *italic*, _underline_, ~~strike~~, ==highlight==, `code`, #tag, links) as styled text.
 * A link is underlined; with [onLink] a tap on it opens it (on a card, which is a button already, it is only
 * underlined).
 */
fun markdownText(s: String, onLink: ((String) -> Unit)? = null, refs: References = References.None): AnnotatedString = buildAnnotatedString {
    inlineSegments(s, refs).forEach { seg ->
        val style = SpanStyle(
            fontWeight = if (seg.bold || seg.tag) FontWeight.Bold else null,
            fontStyle = if (seg.italic) FontStyle.Italic else null,
            textDecoration = TextDecoration.combine(
                listOfNotNull(
                    TextDecoration.Underline.takeIf { seg.underline || seg.link != null },
                    TextDecoration.LineThrough.takeIf { seg.strike },
                ),
            ),
            fontFamily = if (seg.code) FontFamily.Monospace else null,
            background = when {
                seg.highlight -> HighlightBg
                seg.tag || seg.code -> TagBg
                else -> Color.Unspecified
            },
            color = if (seg.highlight) HighlightInk else Color.Unspecified,
            // a footnote's number, small and raised
            fontSize = if (seg.footnote) 0.7.em else TextUnit.Unspecified,
            baselineShift = if (seg.footnote) BaselineShift.Superscript else null,
        )
        val link = seg.link
        if (link != null && onLink != null) {
            withLink(LinkAnnotation.Url(link, TextLinkStyles(style)) { onLink(link) }) { append(seg.text) }
        } else withStyle(style) { append(seg.text) }
    }
}

/** Opens a link of a note in the app that takes it, or says that none can. */
@Composable
fun rememberLinkOpener(): (String) -> Unit {
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current
    return remember(uriHandler, context) {
        { url ->
            runCatching { uriHandler.openUri(url) }.onFailure {
                Toast.makeText(context, "No app can open this link", Toast.LENGTH_SHORT).show()
            }
        }
    }
}

/**
 * A note rendered on a header ([h]: a space colour, or grey in low colour), with tappable to-dos and links; the line
 * [titleLine], the heading the title above it is taken from, isn't shown again.
 */
@Composable
fun NotePreview(body: String, h: Header, modifier: Modifier = Modifier, titleLine: Int? = null, onToggle: (Int) -> Unit) {
    val all = remember(body) { parseBlocks(body) }
    val openLink = rememberLinkOpener()
    val refs = remember(body) { noteReferences(body) }
    val md = remember(openLink, refs) { { s: String -> markdownText(s, openLink, refs) } }
    // the footnotes go at the end, in the order of their numbers
    val blocks = remember(all, titleLine) { all.filterNot { it.line == titleLine || it.kind == BlockKind.Footnote } }
    val footnotes = remember(all) { all.filter { it.kind == BlockKind.Footnote }.sortedBy { it.level } }
    Column(
        modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (all.isEmpty()) Text("Nothing to preview yet.", color = h.fg, fontSize = 17.sp)
        blocks.forEach { b ->
            when (b.kind) {
                BlockKind.Code -> CodeBlock(b.text, h)
                BlockKind.Rule -> TitleRule(h.fg.copy(alpha = 0.28f), Modifier.padding(vertical = 8.dp))
                BlockKind.Table -> b.table?.let { TableBlock(it, h, md) }
                BlockKind.Quote -> if (b.callout != null) CalloutBlock(b, b.callout, h, md) else TextBlock(b, h, md, onToggle)
                else -> TextBlock(b, h, md, onToggle)
            }
        }
        if (footnotes.isNotEmpty()) Footnotes(footnotes, h, md)
    }
}

private val headings = setOf(BlockKind.H1, BlockKind.H2, BlockKind.H3)

/** A heading, a paragraph, a quote or a list item, with its tick, dot or number. */
@Composable
private fun TextBlock(b: Block, h: Header, md: (String) -> AnnotatedString, onToggle: (Int) -> Unit) {
    Row(
        // a sub-item sits one step in for each level
        Modifier.padding(top = if (b.kind in headings) 8.dp else 0.dp, start = 28.dp * b.level),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        when (b.kind) {
            BlockKind.Todo -> Box(
                Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(role = Role.Checkbox) { onToggle(b.line) }
                    .semantics { contentDescription = (if (b.done) "Mark as not done: " else "Mark as done: ") + b.text },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .size(20.dp)
                        .background(if (b.done) h.fg else Color.Transparent, RoundedCornerShape(6.dp))
                        .border(2.dp, h.fg, RoundedCornerShape(6.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (b.done) Icon(AppIcons.CheckBold, null, tint = h.bg, modifier = Modifier.size(14.dp))
                }
            }
            BlockKind.Bullet -> ListDot(b.level, h.fg, Modifier.padding(top = 10.dp))
            BlockKind.Numbered -> Text(b.marker, color = h.fg, fontSize = 17.sp, lineHeight = 25.sp, fontWeight = FontWeight.Medium)
            else -> {}
        }
        val (size, weight, lh) = when (b.kind) {
            BlockKind.H1 -> Triple(24.sp, FontWeight.Bold, 30.sp)
            BlockKind.H2 -> Triple(20.sp, FontWeight.Bold, 26.sp)
            BlockKind.H3 -> Triple(18.sp, FontWeight.Bold, 24.sp)
            else -> Triple(17.sp, FontWeight.Normal, 25.sp)
        }
        Text(
            md(if (b.kind == BlockKind.Quote) "“${quoteLines(b.text)}”" else b.text),
            modifier = Modifier.weight(1f).padding(top = if (b.kind == BlockKind.Todo) 2.dp else 0.dp),
            color = h.fg.copy(alpha = if (b.done) 0.8f else if (b.kind == BlockKind.Quote) 0.92f else 1f),
            fontSize = size,
            fontWeight = weight,
            lineHeight = lh,
            fontStyle = if (b.kind == BlockKind.Quote) FontStyle.Italic else null,
            textDecoration = if (b.done) TextDecoration.LineThrough else null,
        )
    }
}

/** A quote's lines as they read: an item in it ("- milk") has its dot. */
internal fun quoteLines(text: String): String = text.lines().joinToString("\n") { it.replace(quoteItemRe, "$1• ") }

private val quoteItemRe = Regex("^(\\s*)[-*+] (?!\\[)")

/** A callout's title: the one written after its kind, or the kind's name ("WARNING" is "Warning"). */
internal fun calloutTitle(c: Callout) = c.title.ifBlank { c.kind.lowercase().replaceFirstChar { it.uppercase() }.replace('-', ' ') }

/**
 * A callout ("> [!TIP] Title"): its title in bold, then its text, in a box. One written "[!TIP]-" starts closed and
 * "[!TIP]+" open: a tap on the title opens and closes it.
 */
@Composable
private fun CalloutBlock(b: Block, c: Callout, h: Header, md: (String) -> AnnotatedString) {
    var open by remember(b.line, c.fold) { mutableStateOf(c.fold != '-') }
    Column(
        Modifier
            .padding(start = 28.dp * b.level)
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(h.fill)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            if (c.fold == null) Modifier else Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = if (open) "Close" else "Open") { open = !open },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(md(calloutTitle(c)), color = h.fg, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f, fill = false))
            if (c.fold != null) {
                Icon(AppIcons.ChevronDown, null, tint = h.fg, modifier = Modifier.size(16.dp).rotate(if (open) 180f else 0f))
            }
        }
        if (open && b.text.isNotBlank()) Text(md(quoteLines(b.text)), color = h.fg, fontSize = 17.sp, lineHeight = 25.sp)
    }
}

/**
 * A table: the header in bold over a line, each column as wide as its widest cell (a long one wraps at a third of the
 * screen, about), lined up as the line of dashes says; a table wider than the page scrolls sideways.
 */
@Composable
private fun TableBlock(table: MarkdownTable, h: Header, md: (String) -> AnnotatedString) {
    val rows = listOf(table.header) + table.rows
    val columns = table.header.size
    val scroll = rememberScrollState()
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(h.fill)
            // the side with more of the table fades out
            .fadeScrollEdges(scroll)
            .horizontalScroll(scroll)
            .padding(horizontal = 4.dp, vertical = 4.dp),
    ) {
        Layout(
            content = {
                rows.forEachIndexed { r, cells ->
                    cells.forEachIndexed { c, cell ->
                        Text(
                            md(cell),
                            color = h.fg, fontSize = 15.sp, lineHeight = 21.sp,
                            fontWeight = if (r == 0) FontWeight.Bold else null,
                            textAlign = when (table.aligns[c]) {
                                ColumnAlign.Start -> TextAlign.Start
                                ColumnAlign.Center -> TextAlign.Center
                                ColumnAlign.End -> TextAlign.End
                            },
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
                // the line under the header
                Box(Modifier.background(h.fg.copy(alpha = 0.25f)))
            },
        ) { measurables, constraints ->
            val cellMax = 240.dp.roundToPx()
            val cells = measurables.dropLast(1).map { it.measure(Constraints(maxWidth = cellMax)) }
            val widths = IntArray(columns) { c -> rows.indices.maxOf { r -> cells[r * columns + c].width } }
            val heights = IntArray(rows.size) { r -> (0 until columns).maxOf { c -> cells[r * columns + c].height } }
            val line = 1.dp.roundToPx()
            val width = widths.sum().coerceAtLeast(constraints.minWidth)
            val rule = measurables.last().measure(Constraints.fixed(width, line))
            layout(width, heights.sum() + line) {
                var y = 0
                rows.indices.forEach { r ->
                    var x = 0
                    (0 until columns).forEach { c ->
                        val cell = cells[r * columns + c]
                        // a cell narrower than its column goes where the column lines up
                        val dx = when (table.aligns[c]) {
                            ColumnAlign.Start -> 0
                            ColumnAlign.Center -> (widths[c] - cell.width) / 2
                            ColumnAlign.End -> widths[c] - cell.width
                        }
                        cell.place(x + dx, y)
                        x += widths[c]
                    }
                    y += heights[r]
                    if (r == 0) {
                        rule.place(0, y)
                        y += line
                    }
                }
            }
        }
    }
}

/** The footnotes at the end of a note, under a short line: each with its number. */
@Composable
private fun Footnotes(notes: List<Block>, h: Header, md: (String) -> AnnotatedString) {
    Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        TitleRule(h.fg.copy(alpha = 0.28f), Modifier.fillMaxWidth(0.3f).padding(bottom = 4.dp))
        notes.forEach { n ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("${n.level}.", color = h.fg.copy(alpha = 0.8f), fontSize = 14.sp, lineHeight = 20.sp)
                Text(md(n.text), color = h.fg.copy(alpha = 0.8f), fontSize = 14.sp, lineHeight = 20.sp)
            }
        }
    }
}

/**
 * A code block as it is written, in a typewriter font: long lines scroll sideways instead of wrapping, and a long
 * press selects it, to copy.
 */
@Composable
private fun CodeBlock(code: String, h: Header) {
    val scroll = rememberScrollState()
    SelectionContainer {
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(h.fill)
                .fadeScrollEdges(scroll)
                .horizontalScroll(scroll)
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Text(code, color = h.fg, fontSize = 14.sp, lineHeight = 20.sp, fontFamily = FontFamily.Monospace, softWrap = false)
        }
    }
}
