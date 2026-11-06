package com.gabriele.pallino.ui.notes

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Icon
import androidx.compose.material3.ProvideTextStyle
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
import com.gabriele.pallino.ui.theme.CODE_AS_WRITTEN
import com.gabriele.pallino.ui.theme.CodeFamily
import com.gabriele.pallino.ui.theme.Header

/**
 * Inline Markdown (**bold**, *italic*, _underline_, ~~strike~~, ==highlight==, `code`, $formulas$, #tag, links) as
 * styled text, for a [NoteLine], which draws the formulas: one it can't draw shows as it is written, in a typewriter
 * font. A link is underlined; with [onLink] a tap on it opens it (on a card, which is a button already, it is only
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
            fontFamily = if (seg.code || seg.math) CodeFamily else null,
            fontFeatureSettings = if (seg.code || seg.math) CODE_AS_WRITTEN else null,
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
        val shown: AnnotatedString.Builder.() -> Unit = {
            if (seg.math) {
                pushStringAnnotation(FORMULA_TAG, seg.text)
                appendInlineContent(seg.text, "$" + seg.text + "$")
                pop()
            } else append(seg.text)
        }
        val link = seg.link
        if (link != null && onLink != null) {
            withLink(LinkAnnotation.Url(link, TextLinkStyles(style)) { onLink(link) }) { shown() }
        } else withStyle(style) { shown() }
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
fun NotePreview(
    body: String, h: Header, modifier: Modifier = Modifier, titleLine: Int? = null, scrollable: Boolean = true,
    onToggle: (Int) -> Unit,
) {
    val all = remember(body) { parseBlocks(body) }
    val openLink = rememberLinkOpener()
    val refs = remember(body) { noteReferences(body) }
    val md = remember(openLink, refs) { { s: String -> markdownText(s, openLink, refs) } }
    // the footnotes go at the end, in the order of their numbers
    val blocks = remember(all, titleLine) { all.filterNot { it.line == titleLine || it.kind == BlockKind.Footnote } }
    val footnotes = remember(all) { all.filter { it.kind == BlockKind.Footnote }.sortedBy { it.level } }
    // the typeface of notes for all that is written in it
    ProvideTextStyle(NoteText.body) {
        Column(
            modifier
                .fillMaxWidth()
                .then(if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (all.isEmpty()) Text("Nothing to preview yet.", color = h.fg)
            blocks.forEach { b ->
                when (b.kind) {
                    BlockKind.Code -> CodeBlock(b.text, h)
                    BlockKind.Math -> MathBlock(b.text, h)
                    BlockKind.Rule -> TitleRule(h.fg.copy(alpha = 0.28f), Modifier.padding(vertical = 8.dp))
                    BlockKind.Table -> b.table?.let { TableBlock(it, h, md) }
                    BlockKind.Quote -> if (b.callout != null) CalloutBlock(b, b.callout, md) else QuoteBlock(b, h, md)
                    else -> TextBlock(b, h, md, onToggle)
                }
            }
            if (footnotes.isNotEmpty()) Footnotes(footnotes, h, md)
        }
    }
}

/** A heading, a paragraph, a quote or a list item, with its tick, dot or number. */
@Composable
private fun TextBlock(b: Block, h: Header, md: (String) -> AnnotatedString, onToggle: (Int) -> Unit) {
    val heading = when (b.kind) {
        BlockKind.H1 -> 1
        BlockKind.H2 -> 2
        BlockKind.H3 -> 3 + b.level
        else -> 0
    }
    Row(
        // a sub-item sits one step in for each level; a heading has room above it
        Modifier.padding(
            top = if (heading > 0) NoteText.spaceAbove(heading) else 0.dp,
            start = if (heading > 0) 0.dp else 28.dp * b.level,
        ),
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
            BlockKind.Numbered -> Text(b.marker, color = h.fg, fontWeight = FontWeight.Medium)
            else -> {}
        }
        val style = when (heading) {
            0 -> NoteText.body
            1 -> NoteText.h1
            2 -> NoteText.h2
            3 -> NoteText.h3
            else -> NoteText.h4
        }
        NoteLine(
            md(b.text),
            // a small heading in a lighter colour, a ticked item or a quote a little lighter too
            h.fg.copy(alpha = if (b.done || heading > 3) 0.8f else 1f),
            modifier = Modifier.weight(1f).padding(top = if (b.kind == BlockKind.Todo) 2.dp else 0.dp),
            style = style,
            textDecoration = if (b.done) TextDecoration.LineThrough else null,
        )
    }
}

/**
 * A quote: a bar on its left and its text a little lighter than the page's; a quote in a quote (">>") is a step in,
 * with a bar of its own.
 */
@Composable
private fun QuoteBlock(b: Block, h: Header, md: (String) -> AnnotatedString) {
    Row(
        Modifier.padding(start = 16.dp * b.level).fillMaxWidth().height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.width(3.dp).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(h.fg.copy(alpha = 0.45f)))
        NoteLine(md(quoteLines(b.text)), h.fg.copy(alpha = 0.85f), modifier = Modifier.padding(vertical = 2.dp))
    }
}

/** A quote's lines as they read: an item in it ("- milk") has its dot. */
internal fun quoteLines(text: String): String = text.lines().joinToString("\n") { it.replace(quoteItemRe, "$1• ") }

private val quoteItemRe = Regex("^(\\s*)[-*+] (?!\\[)")

/**
 * A table: the header in bold on a band of its own, a thin line between the rows, each column as wide as its widest
 * cell (a long one wraps at a third of the screen, about), lined up as the line of dashes says. A narrow table takes
 * the width of the page, its columns sharing what is left; a wide one scrolls sideways.
 */
@Composable
private fun TableBlock(table: MarkdownTable, h: Header, md: (String) -> AnnotatedString) {
    val rows = listOf(table.header) + table.rows
    val columns = table.header.size
    val lines = rows.size - 1
    val scroll = rememberScrollState()
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(h.fill)
            // the side with more of the table fades out
            .fadeScrollEdges(scroll)
            .horizontalScroll(scroll),
        // the page's width reaches the table, which shares out what its columns leave
        propagateMinConstraints = true,
    ) {
        Layout(
            content = {
                // the header's band, then the lines between the rows (the one under the header a little stronger)
                Box(Modifier.background(h.fg.copy(alpha = 0.10f)))
                repeat(lines) { Box(Modifier.background(h.fg.copy(alpha = if (it == 0) 0.22f else 0.12f))) }
                rows.forEachIndexed { r, cells ->
                    cells.forEachIndexed { c, cell ->
                        NoteLine(
                            md(cell),
                            h.fg, fontSize = 15.sp, lineHeight = 21.sp,
                            fontWeight = if (r == 0) FontWeight.Bold else null,
                            textAlign = when (table.aligns[c]) {
                                ColumnAlign.Start -> TextAlign.Start
                                ColumnAlign.Center -> TextAlign.Center
                                ColumnAlign.End -> TextAlign.End
                            },
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }
            },
        ) { measurables, constraints ->
            val cellMax = 240.dp.roundToPx()
            val cells = measurables.drop(1 + lines).map { it.measure(Constraints(maxWidth = cellMax)) }
            val natural = IntArray(columns) { c -> rows.indices.maxOf { r -> cells[r * columns + c].width } }
            // narrower than the page: the room left goes to the columns, evenly
            val extra = (constraints.minWidth - natural.sum()).coerceAtLeast(0)
            val widths = IntArray(columns) { c -> natural[c] + extra / columns + if (c == columns - 1) extra % columns else 0 }
            val heights = IntArray(rows.size) { r -> (0 until columns).maxOf { c -> cells[r * columns + c].height } }
            val line = 1.dp.roundToPx()
            val width = widths.sum()
            val band = measurables[0].measure(Constraints.fixed(width, heights[0]))
            val rules = (1..lines).map { measurables[it].measure(Constraints.fixed(width, line)) }
            layout(width, heights.sum() + line * lines) {
                // drawn in the order placed: the band under the header's cells
                band.place(0, 0)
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
                    if (r < lines) {
                        rules[r].place(0, y)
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
                NoteLine(md(n.text), h.fg.copy(alpha = 0.8f), fontSize = 14.sp, lineHeight = 20.sp)
            }
        }
    }
}

/**
 * A formula on lines of its own, in the middle of the page; a long one scrolls sideways, as a table does. One that
 * can't be drawn shows as it is written, like code.
 */
@Composable
private fun MathBlock(latex: String, h: Header) {
    val formula = rememberFormulas(listOf(latex), h.fg, NoteText.body.fontSize, inLine = false)[latex]
    if (formula == null) {
        CodeBlock(latex, h)
        return
    }
    val scroll = rememberScrollState()
    BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 4.dp).fadeScrollEdges(scroll)) {
        Box(Modifier.horizontalScroll(scroll).widthIn(min = maxWidth), contentAlignment = Alignment.Center) {
            formula.children(latex)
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
            Text(
                code, color = h.fg, fontSize = 14.sp, lineHeight = 20.sp, fontFamily = CodeFamily, softWrap = false,
                style = LocalTextStyle.current.copy(fontFeatureSettings = CODE_AS_WRITTEN),
            )
        }
    }
}
