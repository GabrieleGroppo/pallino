package me.pallino.ui.notes

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.pallino.logic.notes.ColumnAlign
import me.pallino.logic.notes.MarkdownTable
import me.pallino.ui.fadeScrollEdges
import me.pallino.ui.theme.Header

/** The room around a cell's words. */
internal val CellPadX = 12.dp
internal val CellPadY = 8.dp

/** A column's widest: a longer cell wraps, a third of the screen about. */
private val CellMax = 240.dp

/** Where a table's columns and rows are, in pixels: where each starts, and the last ends. */
internal data class TableLines(val columns: List<Int>, val rows: List<Int>)

internal val ColumnAlign.text: TextAlign
    get() = when (this) {
        ColumnAlign.Start -> TextAlign.Start
        ColumnAlign.Center -> TextAlign.Center
        ColumnAlign.End -> TextAlign.End
    }

/**
 * A table: the header in bold on a band of its own, a thin line between the rows, each column as wide as its widest
 * cell (a long one wraps at a third of the screen, about), lined up as the line of dashes says. A narrow table takes
 * the width of the page, its columns sharing what is left; a wide one scrolls sideways.
 */
@Composable
internal fun TableBlock(table: MarkdownTable, h: Header, md: (String) -> AnnotatedString) {
    val rows = listOf(table.header) + table.rows
    TableGrid(rows.size, table.aligns, h, rememberScrollState()) { r, c -> TableWords(rows[r][c], r, table.aligns[c], h, md) }
}

/** The words of a cell of row [r], drawn. */
@Composable
internal fun TableWords(
    words: String, r: Int, align: ColumnAlign, h: Header, md: (String) -> AnnotatedString, modifier: Modifier = Modifier,
    onTextLayout: (TextLayoutResult) -> Unit = {},
) = NoteLine(
    remember(words, md) { md(words) },
    h.fg, fontSize = 15.sp, lineHeight = 21.sp,
    fontWeight = if (r == 0) FontWeight.Bold else null,
    textAlign = align.text,
    modifier = modifier.padding(horizontal = CellPadX, vertical = CellPadY),
    onTextLayout = onTextLayout,
)

/**
 * The grid of a table, [rows] with its header by the columns of [aligns], each [cell] where it goes. [over] is drawn
 * over the cell it says (row, column), as big as it: the one being written.
 */
@Composable
internal fun TableGrid(
    rows: Int, aligns: List<ColumnAlign>, h: Header, scroll: ScrollState,
    onLines: ((TableLines) -> Unit)? = null,
    over: Pair<Pair<Int, Int>, @Composable () -> Unit>? = null,
    cell: @Composable (Int, Int) -> Unit,
) {
    val columns = aligns.size
    val lines = rows - 1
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
                repeat(rows) { r -> repeat(columns) { c -> Box(propagateMinConstraints = true) { cell(r, c) } } }
                over?.second?.invoke()
            },
        ) { measurables, constraints ->
            val cellMax = CellMax.roundToPx()
            val cells = measurables.subList(1 + lines, 1 + lines + rows * columns)
            // each cell takes its width first, then is as wide and as high as its column and its row: all of it is a tap
            val natural = IntArray(columns) { c -> (0 until rows).maxOf { r -> minOf(cells[r * columns + c].maxIntrinsicWidth(Constraints.Infinity), cellMax) } }
            // narrower than the page: the room left goes to the columns, evenly
            val extra = (constraints.minWidth - natural.sum()).coerceAtLeast(0)
            val widths = IntArray(columns) { c -> natural[c] + extra / columns + if (c == columns - 1) extra % columns else 0 }
            val heights = IntArray(rows) { r -> (0 until columns).maxOf { c -> cells[r * columns + c].maxIntrinsicHeight(widths[c]) } }
            val placed = cells.mapIndexed { i, m -> m.measure(Constraints.fixed(widths[i % columns], heights[i / columns])) }
            val line = 1.dp.roundToPx()
            val width = widths.sum()
            val band = measurables[0].measure(Constraints.fixed(width, heights[0]))
            val rules = (1..lines).map { measurables[it].measure(Constraints.fixed(width, line)) }
            val xs = widths.runningFold(0) { x, w -> x + w }
            val ys = heights.runningFold(0) { y, height -> y + height + line }
            onLines?.invoke(TableLines(xs, ys))
            val writing = over?.let { (at, _) -> measurables.last().measure(Constraints.fixed(widths[at.second], heights[at.first])) }
            layout(width, heights.sum() + line * lines) {
                // drawn in the order placed: the band under the header's cells
                band.place(0, 0)
                rules.forEachIndexed { r, rule -> rule.place(0, ys[r + 1] - line) }
                placed.forEachIndexed { i, cell -> cell.place(xs[i % columns], ys[i / columns]) }
                over?.let { (at, _) -> writing?.place(xs[at.second], ys[at.first]) }
            }
        }
    }
}
