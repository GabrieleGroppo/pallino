package me.pallino.ui.notes

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.PopupProperties
import me.pallino.logic.notes.ColumnAlign
import me.pallino.logic.notes.FormattedText
import me.pallino.logic.notes.TableChange
import me.pallino.logic.notes.TablePlace
import me.pallino.logic.notes.WrittenTable
import me.pallino.ui.AppIcons
import me.pallino.ui.theme.Header
import me.pallino.ui.theme.Ink

/** What a table written in its cells asks of the text it is in. */
internal class TableHost(
    /** Words typed in a cell: the text then, and what is selected in it. */
    val typed: (FormattedText) -> Unit,
    /** The cursor moved in a cell, or words of it selected: the text it is in, and what is selected in it. */
    val select: (FormattedText) -> Unit,
    /** Something done to the table, one step to undo, or the cursor gone to another cell or out of the table. */
    val change: (FormattedText) -> Unit,
    /** The table as its Markdown, the cursor there at a place of the text. */
    val asText: (Int) -> Unit,
    val undo: () -> Unit,
    val redo: () -> Unit,
    /** The keyboard is in a cell, or left it. */
    val onFocus: (Boolean) -> Unit,
    /** The cell being written, from its top to its bottom in the table: kept in sight. */
    val onCell: (Float, Float) -> Unit,
) {
    /** The same, for a table whose grid starts [top] down the text. */
    fun at(top: Float) = TableHost(typed, select, change, asText, undo, redo, onFocus) { from, to -> onCell(top + from, top + to) }
}

/**
 * The words of the cell being written, as its field has them: with the spaces typed around them and what the keyboard
 * is still composing, which the note's text doesn't have.
 */
@Stable
internal class CellWords {
    private var value by mutableStateOf(TextFieldValue())
    private var cell: Pair<Int, Int>? = null

    /** What the field of the cell [at] shows, its [words] and [at]..[to] of them selected in the text. */
    fun shown(at: TablePlace, to: Int, words: String): TextFieldValue {
        val v = value
        if (cell == at.r to at.c && v.text.trim() == words) {
            val lead = v.text.length - v.text.trimStart().length
            fun place(i: Int) = (i - lead).coerceIn(0, words.length)
            if (place(v.selection.min) == at.at && place(v.selection.max) == to) return v
        }
        return TextFieldValue(words, TextRange(at.at, to))
    }

    fun written(at: TablePlace, v: TextFieldValue) {
        cell = at.r to at.c
        value = v
    }
}

/** Where in [words] character [k] of [shown] is: the same words without their marks. */
internal fun throughMarks(words: String, shown: String, k: Int): Int {
    if (words == shown) return k.coerceIn(0, words.length)
    var i = 0
    for (j in 0 until minOf(k, shown.length)) {
        val next = words.indexOf(shown[j], i)
        if (next < 0) return words.length
        i = next + 1
    }
    return i
}

/**
 * [table] drawn as the preview's, and written in its cells: a tap puts the cursor in one, whose field is over it
 * ([at], null when the cursor is elsewhere; [to] is where what is selected ends). Enter goes down and Tab on, making a
 * row past the last; the row and the column being written have a handle each, with what can be done to them, and a "+"
 * under the table makes a row. The note's text stays the one Markdown all along ([WrittenTable]).
 */
@Composable
internal fun TableCells(
    table: WrittenTable, at: TablePlace?, to: Int, h: Header, md: (String) -> AnnotatedString, host: TableHost, focus: FocusRequester,
    modifier: Modifier = Modifier,
) {
    val scroll = rememberScrollState()
    var lines by remember { mutableStateOf<TableLines?>(null) }
    var menu by remember { mutableStateOf<TableMenu?>(null) }
    val words = remember { CellWords() }
    val value = at?.let { words.shown(it, to, table.words(it.r, it.c)) }
    val now by rememberUpdatedState(table)
    val hostNow by rememberUpdatedState(host)
    if (at == null) menu = null
    Box(modifier.semantics { contentDescription = "Table" }) {
        TableGrid(
            table.rows, table.aligns, h, scroll,
            onLines = { l -> if (l != lines) lines = l },
            over = if (at != null && value != null) (at.r to at.c) to {
                CellField(table, at, value, h, words, host, focus)
            } else null,
        ) { r, c ->
            // under its field, the cell being written keeps the room its words need, as they are written
            if (at != null && value != null && at.r == r && at.c == c) Text(
                value.text + "\u200B", style = cellStyle(r, table.aligns[c], h),
                modifier = Modifier.alpha(0f).padding(horizontal = CellPadX, vertical = CellPadY).clearAndSetSemantics { },
            ) else {
                val said = table.words(r, c)
                var laid by remember { mutableStateOf<TextLayoutResult?>(null) }
                fun write(at: Int) = hostNow.change(now.go(r, c, at))
                val pad = with(LocalDensity.current) { Offset(CellPadX.toPx(), CellPadY.toPx()) }
                TableWords(
                    said, r, table.aligns[c], h, md,
                    Modifier
                        .pointerInput(r, c) {
                            detectTapGestures { tap ->
                                val l = laid
                                val shown = l?.layoutInput?.text?.text.orEmpty()
                                write(if (l == null) Int.MAX_VALUE else throughMarks(now.words(r, c), shown, l.getOffsetForPosition(tap - pad)))
                            }
                        }
                        .semantics {
                            if (said.isEmpty()) contentDescription = "Empty, " + cellName(table, r, c)
                            onClick("Write in the cell") { write(Int.MAX_VALUE); true }
                        },
                    onTextLayout = { laid = it },
                )
            }
        }
        val l = lines
        if (at != null && l != null && at.r + 1 < l.rows.size && at.c + 1 < l.columns.size) {
            LaunchedEffect(at.r, l) { hostNow.onCell(l.rows[at.r].toFloat(), l.rows[at.r + 1].toFloat()) }
            TableHandles(table, at, l, scroll.value, h, menu, { menu = it }, host)
        }
    }
}

/** What a cell is called, for TalkBack: its row, and its column's name. */
private fun cellName(table: WrittenTable, r: Int, c: Int): String {
    val column = "column ${c + 1}"
    return if (r == 0) "Header, $column" else "Row $r, ${table.words(0, c).ifEmpty { column }}"
}

private fun cellStyle(r: Int, align: ColumnAlign, h: Header) = TextStyle(
    color = h.fg, fontSize = 15.sp, lineHeight = 21.sp, fontWeight = if (r == 0) FontWeight.Bold else null, textAlign = align.text,
)

/** The field of the cell [at], over it: its words as they are written, with their marks. */
@Composable
private fun CellField(
    table: WrittenTable, at: TablePlace, value: TextFieldValue, h: Header, words: CellWords, host: TableHost, focus: FocusRequester,
) {
    val (r, c) = at
    var laid by remember { mutableStateOf<TextLayoutResult?>(null) }
    val onFocus by rememberUpdatedState(host.onFocus)
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    // gone with its table while the keyboard was in it
    DisposableEffect(Unit) { onDispose { onFocus(false) } }

    fun typed(v: TextFieldValue) {
        words.written(at, v)
        host.typed(table.write(r, c, v.text, v.selection.min, v.selection.max))
    }

    fun change(v: TextFieldValue) {
        if (v.text == value.text) {
            words.written(at, v)
            if (v.selection == value.selection) return
            val lead = v.text.length - v.text.trimStart().length
            fun place(i: Int) = table.placeOf(r, c, maxOf(0, i - lead))
            host.select(FormattedText(table.text, place(v.selection.min), place(v.selection.max)))
            return
        }
        val put = putIn(value.text, v.text)
        when {
            '\n' !in put && '\t' !in put -> typed(v)
            // Enter of a keyboard, with the word it was still composing or alone
            put == "\n" -> host.change(table.enter(r, c))
            put.indexOf('\n') == put.length - 1 && value.composition != null -> {
                val word = table.write(r, c, v.text.replace("\n", ""), v.selection.min - 1)
                host.typed(word)
                host.change(WrittenTable(word.text, table.start, table.end + word.text.length - table.text.length).enter(r, c))
            }
            // pasted: a spreadsheet's cells over the ones they fall on, words on one line
            else -> table.paste(r, c, put)?.let(host.change) ?: run {
                val from = commonStart(value.text, v.text)
                val line = put.trim().replace(LINE_ENDS, " ")
                val text = v.text.substring(0, from) + line + v.text.substring(from + put.length)
                typed(TextFieldValue(text, TextRange(from + line.length)))
            }
        }
    }

    BasicTextField(
        value,
        ::change,
        modifier = Modifier
            .border(2.dp, h.accent, RoundedCornerShape(6.dp))
            .padding(horizontal = CellPadX, vertical = CellPadY)
            .focusRequester(focus)
            .onFocusChanged { onFocus(it.isFocused) }
            .onPreviewKeyEvent { e -> cellKey(e, table, at, value, laid, host) { words.written(at, it) } }
            .semantics { contentDescription = cellName(table, r, c) },
        textStyle = cellStyle(r, table.aligns[c], h),
        cursorBrush = SolidColor(h.fg),
        onTextLayout = { laid = it },
        // Enter goes to the cell under it: a cell has one line, however many it wraps on
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
        keyboardActions = KeyboardActions(onNext = { host.change(table.enter(r, c)) }),
    )
}

private val LINE_ENDS = Regex("""\s*[\r\n]+\s*""")

private fun commonStart(a: String, b: String): Int = a.commonPrefixWith(b).length

/** What was put in [old] to make it [new]. */
private fun putIn(old: String, new: String): String {
    val from = commonStart(old, new)
    var end = 0
    while (end < minOf(old.length, new.length) - from && old[old.length - 1 - end] == new[new.length - 1 - end]) end++
    return new.substring(from, new.length - end)
}

/** The keys of a keyboard with keys, in the cell [at]: whether [e] was one of the table's. */
private fun cellKey(
    e: KeyEvent, table: WrittenTable, at: TablePlace, value: TextFieldValue, laid: TextLayoutResult?, host: TableHost, select: (TextFieldValue) -> Unit,
): Boolean {
    if (e.type != KeyEventType.KeyDown) return false
    val (r, c) = at
    val sel = value.selection
    if ((e.isCtrlPressed || e.isMetaPressed) && !e.isAltPressed) {
        when (e.key) {
            Key.Z -> if (e.isShiftPressed) host.redo() else host.undo()
            Key.Y -> host.redo()
            // the cell's words first; the whole note when it is asked again
            Key.A -> if (sel.min == 0 && sel.max == value.text.length) host.change(FormattedText(table.text, 0, table.text.length)) else {
                select(value.copy(selection = TextRange(0, value.text.length)))
                host.select(table.all(r, c))
            }
            else -> return false
        }
        return true
    }
    if (e.isAltPressed) return false
    when (e.key) {
        Key.Tab -> table.tab(r, c, back = e.isShiftPressed)?.let(host.change)
        Key.Enter, Key.NumPadEnter -> host.change(table.enter(r, c))
        else -> {
            if (e.isShiftPressed || !sel.collapsed) return false
            val next = when (e.key) {
                Key.Backspace -> if (sel.start == 0) table.backspace(r, c) else null
                Key.DirectionLeft -> if (sel.start == 0) table.before(r, c) else null
                Key.DirectionRight -> if (sel.start == value.text.length) table.after(r, c) else null
                // from its first line or its last: a long cell is on more than one
                Key.DirectionUp -> if (laid == null || laid.getLineForOffset(sel.start.coerceAtMost(laid.layoutInput.text.length)) == 0) table.up(r, c, at.at) else null
                Key.DirectionDown -> if (laid == null || laid.getLineForOffset(sel.start.coerceAtMost(laid.layoutInput.text.length)) == laid.lineCount - 1) table.down(r, c, at.at) else null
                else -> null
            } ?: return false
            host.change(next)
        }
    }
    return true
}

private enum class TableMenu { Row, Column }

/** The handles of the row and of the column being written, at the table's edges, and the "+" that makes a row. */
@Composable
private fun TableHandles(
    table: WrittenTable, at: TablePlace, lines: TableLines, scrolled: Int, h: Header, menu: TableMenu?, open: (TableMenu?) -> Unit, host: TableHost,
) {
    val (r, c) = at
    val density = LocalDensity.current
    // not focusable, as the bar's lists: the keyboard stays, and Back closes them here
    BackHandler(enabled = menu != null) { open(null) }
    fun did(change: TableChange, r2: Int, c2: Int) {
        open(null)
        host.change(table.change(change, r2, c2))
    }
    fun px(dp: Int) = with(density) { dp.dp.roundToPx() }

    @Composable
    fun Handle(name: String, x: Int, y: Int, tall: Boolean, icon: ImageVector, onClick: () -> Unit, more: @Composable () -> Unit = {}) = Box(
        Modifier.offset { IntOffset(x - px(if (tall) 9 else 18), y - px(if (tall) 18 else 9)) },
    ) {
        Box(
            Modifier
                .size(width = if (tall) 18.dp else 36.dp, height = if (tall) 36.dp else 18.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(h.strong)
                .clickable(role = Role.Button, onClick = onClick)
                .semantics { contentDescription = name },
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, tint = h.onStrong, modifier = Modifier.size(14.dp).rotate(if (tall) 90f else 0f)) }
        more()
    }

    val middle = (lines.columns[c] + lines.columns[c + 1]) / 2 - scrolled
    Handle("Column: ${table.words(0, c).ifEmpty { "column ${c + 1}" }}", middle.coerceAtLeast(px(18)), 0, tall = false, AppIcons.More, { open(TableMenu.Column) }) {
        HandleMenu(menu == TableMenu.Column, { open(null) }) {
            AlignItem(table.aligns[c], onPick = { did(TableChange.Align(c, it), r, c) })
            MenuItem("Insert column left", AppIcons.Plus) { did(TableChange.AddColumn(c), r, c) }
            MenuItem("Insert column right", AppIcons.Plus) { did(TableChange.AddColumn(c + 1), r, c + 1) }
            if (c > 0) MenuItem("Move column left", AppIcons.ChevronLeft) { did(TableChange.MoveColumn(c, c - 1), r, c - 1) }
            if (c < table.columns - 1) MenuItem("Move column right", AppIcons.ChevronRight) { did(TableChange.MoveColumn(c, c + 1), r, c + 1) }
            if (table.columns > 1) MenuItem("Delete column", AppIcons.Trash, danger = true) { did(TableChange.RemoveColumn(c), r, minOf(c, table.columns - 2)) }
            WholeTableItems(table, at, host) { open(null) }
        }
    }
    Handle("Row: " + if (r == 0) "header" else "row $r", 0, (lines.rows[r] + lines.rows[r + 1]) / 2, tall = true, AppIcons.More, { open(TableMenu.Row) }) {
        HandleMenu(menu == TableMenu.Row, { open(null) }) {
            MenuItem("Insert row above", AppIcons.Plus) { did(TableChange.AddRow(r), r, c) }
            MenuItem("Insert row below", AppIcons.Plus) { did(TableChange.AddRow(r + 1), r + 1, c) }
            if (r > 0) MenuItem("Move row up", AppIcons.ChevronUp) { did(TableChange.MoveRow(r, r - 1), r - 1, c) }
            if (r < table.rows - 1) MenuItem("Move row down", AppIcons.ChevronDown) { did(TableChange.MoveRow(r, r + 1), r + 1, c) }
            if (table.rows > 1) MenuItem("Delete row", AppIcons.Trash, danger = true) { did(TableChange.RemoveRow(r), minOf(r, table.rows - 2), c) }
            WholeTableItems(table, at, host) { open(null) }
        }
    }
    val width = lines.columns.last()
    Handle("Add a row", width.coerceAtMost(px(360)) / 2, lines.rows.last(), tall = false, AppIcons.Plus, { did(TableChange.AddRow(table.rows), table.rows, 0) })
}

@Composable
private fun WholeTableItems(table: WrittenTable, at: TablePlace, host: TableHost, close: () -> Unit) {
    HorizontalDivider(Modifier.padding(vertical = 4.dp), color = Ink.Line)
    MenuItem("Write as Markdown", AppIcons.Code) {
        close()
        host.asText(table.placeOf(at.r, at.c, 0))
    }
    MenuItem("Delete table", AppIcons.Trash, danger = true) {
        close()
        host.change(table.remove())
    }
}

@Composable
private fun HandleMenu(open: Boolean, onDismiss: () -> Unit, content: @Composable () -> Unit) = DropdownMenu(
    expanded = open, onDismissRequest = onDismiss, properties = PopupProperties(focusable = false),
    shape = RoundedCornerShape(16.dp), containerColor = Ink.Elevated,
) { content() }

@Composable
private fun MenuItem(label: String, icon: ImageVector, danger: Boolean = false, onClick: () -> Unit) = DropdownMenuItem(
    text = { Text(label, color = if (danger) Ink.Danger else Ink.Text, fontSize = 15.sp) },
    leadingIcon = { Icon(icon, null, tint = if (danger) Ink.Danger else Ink.Muted, modifier = Modifier.size(20.dp)) },
    onClick = onClick,
)

/** How the column lines up: one of three, the one it has lit. */
@Composable
private fun AlignItem(align: ColumnAlign, onPick: (ColumnAlign) -> Unit) = Row(
    Modifier.padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
) {
    listOf("Left" to ColumnAlign.Start, "Center" to ColumnAlign.Center, "Right" to ColumnAlign.End).forEach { (name, a) ->
        Box(
            Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(if (a == align) Ink.Text else Ink.NeutralContainer)
                .clickable(role = Role.RadioButton) { onPick(a) }
                .semantics { selected = a == align }
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) { Text(name, color = if (a == align) Ink.Elevated else Ink.Text, fontSize = 14.sp) }
    }
}
