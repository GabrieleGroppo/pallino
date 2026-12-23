package me.pallino.ui.notes

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.pallino.logic.notes.ColumnAlign
import me.pallino.logic.notes.LiveMarkdown.Embed
import me.pallino.logic.notes.LiveMarkdown.EmbedKind
import me.pallino.logic.notes.MarkdownTable
import me.pallino.logic.notes.markdown
import me.pallino.logic.notes.tableOf
import me.pallino.logic.notes.unescapeCaption
import me.pallino.ui.AppIcons
import me.pallino.ui.RoundIconButton
import me.pallino.ui.theme.CODE_AS_WRITTEN
import me.pallino.ui.theme.CodeFamily
import me.pallino.ui.theme.Header
import kotlinx.coroutines.delay

/**
 * The editor of a part of a note drawn whole ([embed]; null: closed), coming down from the top of the page, clear of
 * the keyboard: a code block's code and language, a diagram's code with the diagram drawn above it, a formula with
 * itself drawn above it, a table's cells, rows and columns. Code, diagrams and formulas are written with a keyboard
 * that corrects nothing. Closing it (its tick, Back, a tap under it) keeps what was written ([onDone]: the new source
 * and language); [onDelete] takes the part away.
 */
@Composable
internal fun EmbedPanel(
    embed: Embed?,
    h: Header,
    onDone: (Embed, String, String) -> Unit,
    onDelete: (Embed) -> Unit,
    onCopy: (String) -> Unit,
) {
    // the last one opened, so that it goes away as it came
    var last by remember { mutableStateOf(embed) }
    if (embed != null) last = embed
    val shown = last ?: return
    // what is being written, kept by the panel of [shown]
    val edit = remember(shown) { PanelEdit(shown) }
    fun done() {
        embed?.let { onDone(it, edit.result(), edit.info.text) }
    }
    TopPanel(open = embed != null, h, onDismiss = ::done) {
        PanelTop(shown, h, edit, onCopy = { onCopy(edit.result()) }, onDelete = { embed?.let(onDelete) }, onDone = ::done)
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            key(shown) {
                when (shown.kind) {
                    EmbedKind.Table -> TableEditor(edit, h)
                    EmbedKind.Picture -> CaptionEditor(edit, h)
                    else -> SourceEditor(shown, edit, h)
                }
            }
        }
    }
}

/**
 * A panel coming down from the top of the page while [open], clear of the keyboard, over the page darkened: what a part
 * of a note is edited in. Back and a tap under it close it ([onDismiss]). [content] is in a column as high as it
 * needs, up to the room there is: a part that scrolls takes `weight(1f, fill = false)`.
 */
@Composable
internal fun TopPanel(open: Boolean, h: Header, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    BackHandler(enabled = open, onBack = onDismiss)
    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(open, enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.28f)).pointerInput(Unit) { detectTapGestures { onDismiss() } })
        }
        BoxWithConstraints(Modifier.fillMaxSize().imePadding()) {
            val most = maxHeight - 16.dp
            AnimatedVisibility(
                open,
                enter = slideInVertically { -it } + fadeIn(),
                exit = slideOutVertically { -it } + fadeOut(),
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                Surface(
                    Modifier.fillMaxWidth().heightIn(max = most),
                    shape = RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp),
                    color = h.bg,
                    contentColor = h.fg,
                    shadowElevation = 12.dp,
                ) {
                    Column(Modifier.statusBarsPadding().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp), content = content)
                }
            }
        }
    }
}

/** What the panel of [embed] has written so far: its source (or its table's cells) and a code block's language. */
private class PanelEdit(embed: Embed) {
    val kind = embed.kind
    var source by mutableStateOf(
        (if (embed.kind == EmbedKind.Picture) unescapeCaption(embed.source) else embed.source.trim('\n')).let { TextFieldValue(it, TextRange(it.length)) },
    )
    var info by mutableStateOf(TextFieldValue(embed.info))
    private val table = if (embed.kind == EmbedKind.Table) tableOf(embed.source) else null
    /** A table's rows, its header first, each a list of cells. */
    val cells: SnapshotStateList<SnapshotStateList<String>> =
        (table?.let { listOf(it.header) + it.rows } ?: emptyList()).map { it.toMutableStateList() }.toMutableStateList()
    val aligns: SnapshotStateList<ColumnAlign> = (table?.aligns ?: emptyList()).toMutableStateList()
    /** The cell being written: its row (0 the header) and column. */
    var at by mutableStateOf<Pair<Int, Int>?>(null)

    /** What the part holds now, as it is written in the note. */
    fun result(): String =
        if (kind != EmbedKind.Table || cells.isEmpty()) source.text
        else MarkdownTable(cells[0].toList(), aligns.toList(), cells.drop(1).map { it.toList() }).markdown()

    fun addRow() {
        val columns = cells.firstOrNull()?.size ?: 1
        val after = (at?.first ?: cells.lastIndex).coerceAtLeast(0)
        cells.add(after + 1, MutableList(columns) { "" }.toMutableStateList())
    }

    fun addColumn() {
        val after = at?.second ?: (aligns.size - 1)
        cells.forEach { it.add(after + 1, "") }
        aligns.add(after + 1, ColumnAlign.Start)
    }

    fun removeRow() {
        val r = at?.first ?: return
        if (r == 0 || cells.size <= 2) return
        cells.removeAt(r)
        at = null
    }

    fun removeColumn() {
        val c = at?.second ?: return
        if (aligns.size <= 1) return
        cells.forEach { it.removeAt(c) }
        aligns.removeAt(c)
        at = null
    }

    /** The column being written lines up to the start, the middle, the end, then the start again. */
    fun align() {
        val c = at?.second ?: return
        aligns[c] = ColumnAlign.entries[(aligns[c].ordinal + 1) % ColumnAlign.entries.size]
    }
}

/** The panel's top: what it edits, then Copy (code), Delete and the tick that closes it. */
@Composable
private fun PanelTop(embed: Embed, h: Header, edit: PanelEdit, onCopy: () -> Unit, onDelete: () -> Unit, onDone: () -> Unit) {
    val (icon, name) = when (embed.kind) {
        EmbedKind.Code -> AppIcons.CodeBlock to "Code"
        EmbedKind.Diagram -> AppIcons.Diagram to "Diagram"
        EmbedKind.Math -> AppIcons.Formula to "Formula"
        EmbedKind.Formula -> AppIcons.Formula to "Inline Formula"
        EmbedKind.Table -> AppIcons.Table to "Table"
        EmbedKind.Task -> AppIcons.TaskCircle to "Task"
        EmbedKind.Picture -> AppIcons.Picture to "Picture"
    }
    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(icon, null, tint = h.fg, modifier = Modifier.size(20.dp))
        Text(name, color = h.fg, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, modifier = Modifier.weight(1f))
        if (embed.kind == EmbedKind.Code || embed.kind == EmbedKind.Diagram) {
            RoundIconButton(AppIcons.Copy, "Copy code", onCopy, size = 40.dp, iconSize = 18.dp, background = h.fill, tint = h.fg)
        }
        RoundIconButton(AppIcons.Trash, "Delete " + name.lowercase(), onDelete, size = 40.dp, iconSize = 18.dp, background = h.fill, tint = h.fg)
        RoundIconButton(AppIcons.Check, "Done", onDone, size = 40.dp, iconSize = 18.dp, background = h.strong, tint = h.onStrong)
    }
}

/** The words under a picture, in the keyboard of a sentence. */
@Composable
private fun CaptionEditor(edit: PanelEdit, h: Header) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    PanelField(
        edit.source, { edit.source = it }, "Words under the picture", h, NoteText.body.copy(color = h.fg), modifier = Modifier.focusRequester(focus),
        label = "Caption", keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
    )
}

/** A code block's, a diagram's or a formula's source, with what it draws above it (a formula, a diagram). */
@Composable
private fun SourceEditor(embed: Embed, edit: PanelEdit, h: Header) {
    val code = TextStyle(color = h.fg, fontFamily = CodeFamily, fontFeatureSettings = CODE_AS_WRITTEN, fontSize = 15.sp, lineHeight = 21.sp)
    when (embed.kind) {
        EmbedKind.Math, EmbedKind.Formula -> FormulaShown(edit.source.text, embed.kind == EmbedKind.Formula, h)
        EmbedKind.Diagram -> {
            // drawn again once writing stops a moment: each drawing takes a while
            var drawn by remember { mutableStateOf(edit.source.text) }
            LaunchedEffect(edit.source.text) {
                delay(DIAGRAM_PAUSE_MS)
                drawn = edit.source.text
            }
            Box(Modifier.fillMaxWidth().heightIn(max = 260.dp), contentAlignment = Alignment.Center) { DiagramBlock(drawn, h) }
        }
        else -> {}
    }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    PlainKeyboard(plain = true) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (embed.kind == EmbedKind.Code) {
                PanelField(
                    edit.info, { edit.info = it }, "Language (kotlin, python…)", h,
                    code.copy(fontSize = 13.sp), singleLine = true, label = "Language",
                )
            }
            PanelField(
                edit.source, { edit.source = it }, if (embed.kind == EmbedKind.Table) "" else "Write here", h, code,
                modifier = Modifier.focusRequester(focus), label = when (embed.kind) {
                    EmbedKind.Code -> "Code"
                    EmbedKind.Diagram -> "Mermaid code"
                    else -> "LaTeX"
                },
            )
        }
    }
}

/** A formula as the note draws it, as big as it can be read, or why it can't be drawn yet. */
@Composable
private fun FormulaShown(latex: String, inLine: Boolean, h: Header) {
    val drawn = if (latex.isBlank()) null else rememberFormulas(listOf(latex.trim()), h.fg, 20.sp, inLine = inLine)[latex.trim()]
    Box(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).background(h.fill, RoundedCornerShape(14.dp)).horizontalScroll(rememberScrollState()).padding(12.dp),
        contentAlignment = Alignment.Center,
    ) {
        when {
            drawn != null -> drawn.children(latex.trim())
            latex.isBlank() -> Text("The formula shows here as you write it", color = h.fg.copy(alpha = 0.6f), fontSize = 14.sp)
            else -> Text("Not a formula that can be drawn yet", color = h.fg.copy(alpha = 0.6f), fontSize = 14.sp)
        }
    }
}

/** A text field of the panel, on a box of the page's fill. */
@Composable
private fun PanelField(
    value: TextFieldValue, onChange: (TextFieldValue) -> Unit, placeholder: String, h: Header, style: TextStyle,
    modifier: Modifier = Modifier, singleLine: Boolean = false, label: String,
    keyboard: KeyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false),
) {
    BasicTextField(
        value, onChange,
        modifier = modifier.fillMaxWidth().semantics { contentDescription = label },
        textStyle = style,
        singleLine = singleLine,
        cursorBrush = SolidColor(h.fg),
        keyboardOptions = keyboard,
        decorationBox = { inner ->
            Box(Modifier.fillMaxWidth().background(h.fill, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 12.dp)) {
                if (value.text.isEmpty()) Text(placeholder, style = style.copy(color = h.fg.copy(alpha = 0.5f)))
                inner()
            }
        },
    )
}

/** A table's cells, to write in, with buttons to add and take away rows and columns where the cursor is. */
@Composable
private fun TableEditor(edit: PanelEdit, h: Header) {
    Column(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
        edit.cells.forEachIndexed { r, row ->
            Row {
                row.forEachIndexed { c, cell ->
                    val here = edit.at == r to c
                    BasicTextField(
                        cell, { row[c] = it },
                        modifier = Modifier
                            .width(136.dp)
                            .padding(2.dp)
                            .background(if (r == 0) h.fill else Color.Transparent, RoundedCornerShape(8.dp))
                            .border(if (here) 2.dp else 1.dp, h.fg.copy(alpha = if (here) 0.8f else 0.2f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                            .onFocusChanged { if (it.isFocused) edit.at = r to c }
                            .semantics { contentDescription = "Row ${r + 1}, column ${c + 1}" },
                        textStyle = TextStyle(color = h.fg, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = if (r == 0) FontWeight.SemiBold else null),
                        cursorBrush = SolidColor(h.fg),
                        maxLines = 4,
                    )
                }
            }
        }
    }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val r = edit.at?.first
        TableButton("Row", AppIcons.Plus, h, enabled = true) { edit.addRow() }
        TableButton("Column", AppIcons.Plus, h, enabled = true) { edit.addColumn() }
        TableButton("Row", AppIcons.Minus, h, enabled = r != null && r > 0 && edit.cells.size > 2) { edit.removeRow() }
        TableButton("Column", AppIcons.Minus, h, enabled = edit.at != null && edit.aligns.size > 1) { edit.removeColumn() }
        val align = edit.at?.second?.let { edit.aligns.getOrNull(it) }
        TableButton(
            when (align) {
                ColumnAlign.Center -> "Centred"
                ColumnAlign.End -> "To the end"
                else -> "To the start"
            },
            AppIcons.Table, h, enabled = align != null,
        ) { edit.align() }
    }
}

/** A button under a table: [name] with [icon] ("+ Row"), faint when it can't be used now. */
@Composable
private fun TableButton(name: String, icon: androidx.compose.ui.graphics.vector.ImageVector, h: Header, enabled: Boolean, onClick: () -> Unit) {
    val alpha = if (enabled) 1f else 0.4f
    Row(
        Modifier
            .widthIn(min = 48.dp)
            .background(h.fill.copy(alpha = h.fill.alpha * alpha), RoundedCornerShape(20.dp))
            .pointerInput(enabled) { if (enabled) detectTapGestures { onClick() } }
            .semantics { contentDescription = (if (icon == AppIcons.Minus) "Remove " else if (icon == AppIcons.Plus) "Add " else "Line up ") + name.lowercase() }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icon, null, tint = h.fg.copy(alpha = alpha), modifier = Modifier.size(16.dp))
        Text(name, color = h.fg.copy(alpha = alpha), fontSize = 14.sp)
    }
}

/** How long writing a diagram stops before it is drawn again. */
private const val DIAGRAM_PAUSE_MS = 600L

