package me.pallino.ui.notes

import android.annotation.SuppressLint
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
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
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.AndroidClipboard
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import me.pallino.logic.notes.CalloutBox
import me.pallino.logic.notes.FormatCommand
import me.pallino.logic.notes.FormatMark
import me.pallino.logic.notes.FormattedText
import me.pallino.logic.notes.LiveMarkdown
import me.pallino.logic.notes.LiveMarkdown.EmbedKind
import me.pallino.logic.notes.SlashBlock
import me.pallino.logic.notes.SlashChoice
import me.pallino.logic.notes.WrittenTable
import me.pallino.logic.notes.caretOffTaskLines
import me.pallino.logic.notes.inPlainBlock
import me.pallino.logic.notes.pictureLineAt
import me.pallino.logic.notes.placeAfter
import me.pallino.logic.notes.resizePicture
import me.pallino.logic.notes.slashChoices
import me.pallino.logic.notes.slashChosen
import me.pallino.logic.notes.tableWritten
import me.pallino.logic.notes.textChanges
import me.pallino.logic.notes.tickedTodo
import me.pallino.ui.WritingGutter
import me.pallino.ui.reachIntoMargin

/**
 * The text of a note being written, the one editor of the app: on a note's page and on Add, for a note and for a task.
 * One page that scrolls, the whole height for writing: the field is as tall as its text, and a tap anywhere under it
 * writes at the end. Writing stays comfortable ([comfortableScroll]): the line with the cursor is kept in the upper part of the
 * room left, clear of the keyboard and of what floats at the bottom ([floatingTop], in the window), as the text or the
 * room change; scrolling by hand is left alone, and so is the finger choosing where to write (words selected, the
 * cursor moved with a tap or its handle), so that both handles of a selection stay where the finger left them. What the bar over the keyboard writes goes through
 * [onValueChange] too, so the field doesn't know about it: the page puts its bar where it fits.
 *
 * Rendered ([markdown]), it is the web's Live view (live.ts): a table is written in its cells, a picture is one thing
 * that is selected and resized, code is lines of its own, a diagram or a formula is its text while the cursor is in it,
 * a callout its box, and "/" lists the blocks a line can become ([slash]). The text stays the one Markdown throughout.
 */
@Composable
internal fun NoteWritingField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    textStyle: TextStyle,
    cursor: Color,
    /** Shown while nothing is written. */
    placeholder: String,
    placeholderColor: Color,
    /** What TalkBack calls the field. */
    description: String,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester = remember { FocusRequester() },
    onFocusChanged: (Boolean) -> Unit = {},
    /** The top, in the window, of what floats over the bottom of the room (none: nothing). */
    floatingTop: () -> Float = { Float.POSITIVE_INFINITY },
    keyboardOptions: KeyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
    /** Stretches of the text shown in colour, as they are typed (a task's day, #tags…); the text itself stays plain. */
    marks: List<TextMark> = emptyList(),
    /**
     * A note's Markdown rendered as it is typed, in these colours ([LiveMarkdown]): its marks out of sight but on the
     * lines the cursor is on, a tap on a to-do's box ticks it. Null: the text as it is written.
     */
    markdown: MarkdownInk? = null,
    /** Where the page starts while nothing is written yet: the line of this place of the text, at the top. */
    startAt: Int? = null,
    /**
     * With [markdown], diagrams, formulas, tables, pictures and tasks drawn whole, and what they need of the page.
     * Null: they stay as they are written.
     */
    embeds: EmbedActions? = null,
    /** The text after something done to it that is one step to undo (a table's row, a choice of "/", a picture's size). */
    onStep: (TextFieldValue) -> Unit = onValueChange,
    /** What "/" lists after the blocks. Null: a "/" is only that. */
    slash: List<SlashAction>? = null,
    /** Undo and Redo, and a command of the bar, asked by a keyboard with keys. Null: as the system does them. */
    onUndo: (() -> Unit)? = null,
    onRedo: (() -> Unit)? = null,
    onCommand: ((FormatCommand) -> Unit)? = null,
) {
    val scroll = rememberScrollState()
    var focused by remember { mutableStateOf(false) }
    // where the text is in the page, how it is laid out, and where the page's room ends in the window: where the cursor
    // is, and how much of the room the floating buttons take
    var top by remember { mutableFloatStateOf(0f) }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    var roomBottom by remember { mutableFloatStateOf(0f) }
    val guard = with(LocalDensity.current) { 24.dp.toPx() }
    val latest by rememberUpdatedState(value)
    val floating by rememberUpdatedState(floatingTop)
    // the keyboard is in the text, or in a cell of a table of it
    var inCell by remember { mutableStateOf(false) }
    val writing = focused || inCell
    // the text rendered, the line with the cursor as it is written
    val shownLine = remember { ShownLine() }
    val revealed = if (markdown == null) null else remember(value.text, value.selection, writing) { shownLine.of(value.text, value.selection, writing) }
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    // the parts drawn whole: their formulas measured a few at a time, the room kept for each
    val book = if (embeds != null && markdown != null) rememberFormulaBook(markdown.text, textStyle.fontSize) else null
    val lineHeight = with(density) { textStyle.lineHeight.toPx() }
    val sizes = if (book != null) remember(book, density, lineHeight) { EmbedSizes(book, density, lineHeight) } else null
    val version = sizes?.version ?: 0
    // the text rendered and its layout, the last time they went together: where the parts drawn whole are
    val lastDrawn = remember { arrayOfNulls<Pair<LiveMarkdown, TextLayoutResult>>(1) }
    // a table being written by hand, "|" after "|", stays its Markdown until the cursor leaves it; [asText] when that
    // was asked for a table already there
    val byHand = remember { booleanArrayOf(false) }
    var asText by remember { mutableIntStateOf(0) }
    val folds = remember { CalloutFolds() }.also { it.moved(value.text) }
    val live = if (markdown != null) remember(value.text, revealed, version, asText, folds.version) {
        LiveMarkdown.of(value.text, revealed, sizes?.let { it::room }, byHand[0], folds::folded).also { l ->
            if (l.embeds.none { it.kind == EmbedKind.Table && value.selection.min in it.start..it.end }) byHand[0] = false
        }
    } else null
    val liveNow by rememberUpdatedState(live)
    // the tasks drawn in the text: a tap on one's box ticks it, on the rest opens it
    val tasksNow by rememberUpdatedState(LocalNoteTasks.current)
    // the cell with the cursor: the table it is in, its place, and where what is selected ends
    val cell = if (live == null || embeds == null || !writing) null else remember(live, value.selection) {
        live.embeds.firstOrNull { it.drawn && it.kind == EmbedKind.Table && value.selection.min >= it.start && value.selection.max <= it.end }?.let { e ->
            WrittenTable(value.text, e.start, e.end).selected(value.selection.min, value.selection.max)?.let { (at, to) -> Triple(e, at, to) }
        }
    }
    val cellFocus = remember { FocusRequester() }
    // where that cell is in the text, to keep it in sight
    val cellAt = remember { arrayOfNulls<Pair<Float, Float>>(1) }
    if (cell == null) cellAt[0] = null
    val cellNow by rememberUpdatedState(cell)
    // the page knows of the text and its cells as one: the keyboard goes from one to the other in between
    val told by rememberUpdatedState(onFocusChanged)
    LaunchedEffect(writing) { told(writing) }
    DisposableEffect(Unit) { onDispose { told(false) } }
    // the cursor taken out of a table by something else than its cell (an undo, a block of the bar): the text's again
    val wasInCell = remember { booleanArrayOf(false) }
    val left = wasInCell[0] && cell == null && inCell
    SideEffect { wasInCell[0] = cell != null }
    LaunchedEffect(left) { if (left) runCatching { focusRequester.requestFocus() } }
    // the keyboard given to the text with the cursor in a table (the bar gives it back there): it is its cell's
    LaunchedEffect(focused, cell == null) { if (focused && cell != null) runCatching { cellFocus.requestFocus() } }
    val picture = if (writing) live?.pictureSelected(value.selection.min, value.selection.max) else null
    // a formula's room: the figure space kept for it, as wide as the formula
    val keptWidth = remember(textStyle, measurer) { measurer.measure(LiveMarkdown.KEPT.toString(), textStyle).size.width.toFloat().coerceAtLeast(1f) }
    // in code and formulas, a keyboard that corrects nothing
    var plain by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        snapshotFlow { if (focused || inCell) latest.text to latest.selection.start else null }
            .debounce(PLAIN_PAUSE_MS)
            .collect { at -> plain = at != null && inPlainBlock(at.first, at.second) }
    }
    // the formulas not measured yet, the ones in sight first
    if (sizes != null) LaunchedEffect(sizes) {
        snapshotFlow { liveNow }.filterNotNull().collectLatest { l ->
            val near = layout?.takeIf { it.layoutInput.text.text == l.shown }?.let { laid ->
                l.toWritten(laid.getOffsetForPosition(Offset(0f, scroll.value - top + scroll.viewportSize / 2f)))
            } ?: 0
            sizes.measureSome(l, near)
        }
    }
    LaunchedEffect(scroll) {
        var room = -1
        var wasFocused = false
        var written: String? = null
        snapshotFlow {
            Comfort(
                focused || inCell, layout, latest.selection.end, scroll.viewportSize, (roomBottom - floating()).coerceAtLeast(0f),
                latest.text, selecting = !latest.selection.collapsed,
            )
        }
            .collect { c ->
                if (!c.focused || c.layout == null) {
                    wasFocused = c.focused
                    return@collect
                }
                // the room changed (the keyboard, the shortcuts) or writing starts: the line goes a third down
                val jump = c.viewport != room || !wasFocused
                // the text changed (typed, pasted, a command of the bar), not only where the cursor is
                val wrote = c.text != written
                room = c.viewport
                wasFocused = true
                written = c.text
                // words being selected, or the cursor moved by the finger (a tap, its handle dragged): the page stays
                // still under it, as in any editor, so that both handles stay where the finger left them; what is
                // written next brings the line up
                if (c.selecting || !(jump || wrote)) return@collect
                suspend fun settle(jump: Boolean) {
                    val laid = layout ?: return
                    // words selected in the meantime (the frames waited below) are left alone too
                    if (!latest.selection.collapsed) return
                    val at = liveNow?.toShown(latest.selection.end) ?: latest.selection.end
                    // in a table, its cell, once it is laid out
                    if (cellNow != null) withFrameNanos { }
                    val line = laid.getCursorRect(at.coerceIn(0, laid.layoutInput.text.length))
                    val (from, to) = cellAt[0] ?: (line.top to line.bottom)
                    val covered = (roomBottom - floating()).coerceAtLeast(0f)
                    comfortableScroll(top + from, top + to, scroll.value, scroll.viewportSize, covered, guard, jump)
                        ?.let { scroll.scrollTo(it.coerceIn(0, scroll.maxValue)) }
                }
                settle(jump)
                // the focus also brings the cursor into sight as it was a moment before (the end of the text, before a
                // tap moved it): once that is done, the line is put back where it belongs
                if (jump) {
                    repeat(3) { withFrameNanos { } }
                    settle(jump = true)
                }
            }
    }
    // the page opened where it was left, as the preview does, unless writing has started already
    val start = remember { startAt }
    LaunchedEffect(scroll) {
        val at = start ?: return@LaunchedEffect
        val laid = snapshotFlow { layout }.filterNotNull().first()
        // the room the page has is known a frame after the text is laid out
        withFrameNanos { }
        if (writing) return@LaunchedEffect
        val shown = (liveNow?.toShown(at) ?: at).coerceIn(0, laid.layoutInput.text.length)
        val line = laid.getLineForOffset(shown)
        val y = top + laid.getLineTop(line) - (laid.getLineBottom(line) - laid.getLineTop(line))
        scroll.scrollTo(y.toInt().coerceIn(0, scroll.maxValue))
    }
    val rects = remember { HashMap<Int, Rect>() }
    val change by rememberUpdatedState(onValueChange)
    val step by rememberUpdatedState(onStep)
    /**
     * [v] with its cursor where words go: off the tasks drawn whole, on a line of its own (the text gets an empty one
     * after a task that ends it), and on a picture, all of it selected. As it is when they aren't drawn whole.
     */
    fun settled(v: TextFieldValue): TextFieldValue {
        if (markdown == null || embeds == null || !v.selection.collapsed) return v
        pictureLineAt(v.text, v.selection.start)?.let { return v.copy(selection = TextRange(it.first, it.last + 1)) }
        val (text, at) = caretOffTaskLines(v.text, v.selection.start) ?: return v
        return v.copy(text = text, selection = TextRange(at))
    }
    // the cursor put there by the page (a task just made, the note opened where it was left): off it too
    if (focused) LaunchedEffect(value.text, value.selection) {
        val off = settled(value)
        if (off != value) change(off)
    }
    /** [t] as the text's value, the keyboard in the text when its cursor is out of the tables. */
    fun goTo(t: FormattedText, asStep: Boolean) {
        val v = settled(TextFieldValue(t.text, TextRange(t.start, t.end)))
        // before the cell goes, so that the keyboard stays up
        if (inCell && tableWritten(v.text, v.selection.min, v.selection.max) == null) runCatching { focusRequester.requestFocus() }
        // a table put in, or changed by its handles, is drawn
        if (asStep) byHand[0] = false
        if (asStep && v.text != latest.text) step(v) else change(v)
        // a tap on a cell or a picture starts the writing
        if (!focused && !inCell) runCatching { focusRequester.requestFocus() }
    }
    fun writeAt(from: Int, to: Int = from) {
        goTo(FormattedText(latest.text, from, to), asStep = false)
    }
    // "/" just typed, and where: the list shows while the cursor is after it and what follows says a block
    var slashStart by remember { mutableStateOf<Int?>(null) }
    val slashNow = if (slash != null && focused && slashStart != null && value.selection.collapsed) remember(value.text, value.selection, live, slashStart) {
        slashIn(value.text, value.selection.start, live)?.takeIf { it.start == slashStart }
    } else null
    if (slashStart != null && focused && slashNow == null) SideEffect { slashStart = null }
    val choices = if (slashNow == null) emptyList() else remember(slashNow.query, slash) { slashChoices(SlashBlock.entries + slash.orEmpty(), slashNow.query) }
    // the line it is by: the one before, until the text just typed is laid out
    val slashLine = remember { arrayOfNulls<Rect>(1) }
    var lit by remember(slashNow?.query) { mutableIntStateOf(0) }
    BackHandler(enabled = choices.isNotEmpty()) { slashStart = null }
    fun choose(c: SlashChoice) {
        val at = slashNow ?: return
        slashStart = null
        val cursor = latest.selection.start
        when (c) {
            is SlashBlock -> goTo(slashChosen(latest.text, at.start, cursor, c.command), asStep = true)
            is SlashAction -> {
                val words = c.insert()
                goTo(FormattedText(latest.text.replaceRange(at.start, cursor, words), at.start + words.length), asStep = true)
                c.act()
            }
        }
    }
    /** What a key of the text's keyboard made of it, [v]. */
    fun typed(v: TextFieldValue) {
        val old = latest
        // the keyboard goes to a cell, and the text lets go of what is selected there: the cell's now
        if (cellNow != null && v.text == old.text && v.selection == TextRange(old.selection.max)) return
        val l = liveNow?.takeIf { it.text == old.text }
        val put = v.text.length - old.text.length
        val at = v.selection.start
        // Enter takes the block lit in the list of "/"
        if (choices.isNotEmpty() && put == 1 && at > 0 && v.text[at - 1] == '\n' && v.text.removeRange(at - 1, at) == old.text) return choose(choices[lit.coerceIn(choices.indices)])
        // with a picture selected, it goes, or what is typed goes under it
        if (v.text != old.text && l != null) l.pictureSelected(old.selection.min, old.selection.max)?.let { e -> return goTo(l.overPicture(e, v.text), asStep = true) }
        if (put >= 1 && at > 0 && v.selection.collapsed && v.text[at - 1] == '/') slashStart = at - 1
        // Enter on a closed callout goes on under it, not in what is out of sight
        if (put == 1 && v.selection.collapsed && at > 0 && v.text[at - 1] == '\n') l?.callouts?.firstOrNull { it.folded && old.selection.start in it.start..it.end }?.let { c ->
            return goTo(FormattedText(old.text.replaceRange(c.end, c.end, "\n"), c.end + 1), asStep = true)
        }
        // a key that would break a part drawn whole goes into it, or leaves it be
        val kept = l?.keptWhole(old.text, v.text, at)
        // a table made by a key is written by hand; one that comes whole, pasted, is drawn
        if (kept == null && v.text != old.text) byHand[0] = put < 2 || '\n' !in v.text.substring((at - put).coerceIn(0, at), at)
        change(if (kept == null) settled(v) else TextFieldValue(kept.text, TextRange(kept.start, kept.end)))
    }
    /** A key of a keyboard with keys: whether it was one of the text's own. */
    fun key(e: KeyEvent): Boolean {
        if (e.type != KeyEventType.KeyDown) return false
        if (choices.isNotEmpty()) when (e.key) {
            Key.DirectionDown -> return true.also { lit = (lit + 1) % choices.size }
            Key.DirectionUp -> return true.also { lit = (lit + choices.size - 1) % choices.size }
            Key.Enter, Key.NumPadEnter, Key.Tab -> return true.also { choose(choices[lit.coerceIn(choices.indices)]) }
            Key.Escape -> return true.also { slashStart = null }
        }
        if ((e.isCtrlPressed || e.isMetaPressed) && !e.isAltPressed) {
            val mark = when (e.key) {
                Key.B -> FormatMark.Bold
                Key.I -> FormatMark.Italic
                Key.U -> FormatMark.Underline
                else -> null
            }
            when {
                e.key == Key.Z && !e.isShiftPressed && onUndo != null -> onUndo()
                (e.key == Key.Z || e.key == Key.Y) && onRedo != null -> onRedo()
                mark != null && onCommand != null -> onCommand(FormatCommand.Mark(mark))
                else -> return false
            }
            return true
        }
        // the lines further in or out, as on the web: the keyboard doesn't leave the text
        if (e.key == Key.Tab && !e.isAltPressed && onCommand != null) {
            onCommand(FormatCommand.Indent(more = !e.isShiftPressed))
            return true
        }
        // a selected picture is gone past in one step
        val p = liveNow?.pictureSelected(latest.selection.min, latest.selection.max) ?: return false
        when (e.key) {
            Key.DirectionLeft, Key.DirectionUp -> if (p.start > 0) writeAt(p.start - 1)
            Key.DirectionRight, Key.DirectionDown -> if (p.end < latest.text.length) writeAt(p.end + 1)
            else -> return false
        }
        return true
    }
    fun writeAtTheEnd() {
        val end = latest.text.length
        // under a table or a picture that ends the text, a line to write on
        val last = liveNow?.embeds?.lastOrNull()?.takeIf { it.drawn && it.end == end && (it.kind == EmbedKind.Table || it.kind == EmbedKind.Picture) }
        if (last != null) goTo(FormattedText(latest.text + "\n", end + 1), asStep = true) else change(latest.copy(selection = TextRange(end)))
        runCatching { focusRequester.requestFocus() }
    }
    // a tap anywhere in the room the text leaves writes at its end: the text itself takes its own taps first
    Column(
        modifier.onGloballyPositioned { roomBottom = it.boundsInWindow().bottom }
            .pointerInput(Unit) { detectTapGestures { writeAtTheEnd() } }
            .verticalScroll(scroll),
    ) {
        val coloured = if (live != null && markdown != null) remember(live, markdown, keptWidth) {
            LiveMarkdownLook(live, revealed, markdown, sizes?.let { s -> { e: LiveMarkdown.Embed -> s.formulaWidth(e)?.div(keptWidth) } })
        }
        else remember(marks) {
            if (marks.isEmpty()) VisualTransformation.None else VisualTransformation { text ->
                TransformedText(
                    buildAnnotatedString {
                        append(text)
                        marks.forEach { m -> if (m.range.last < text.length) addStyle(SpanStyle(color = m.colour), m.range.first, m.range.last + 1) }
                    },
                    OffsetMapping.Identity,
                )
            }
        }
        val markPad = with(LocalDensity.current) { 3.dp.toPx() }
        // the window of the text where the parts drawn whole are made: what is in sight, a screen above and below,
        // moved by half screens so that scrolling doesn't make them again at each frame
        val window by remember(scroll) {
            derivedStateOf {
                val step = maxOf(scroll.viewportSize / 2, 1)
                val at = (scroll.value - top).toInt() / step * step
                (at - scroll.viewportSize).toFloat() to (at + 2 * scroll.viewportSize + step).toFloat()
            }
        }
        // copied or cut, a task goes to other apps as the to-do it stands for, and comes back as the task
        val system = LocalClipboard.current
        @SuppressLint("VisibleForTests")
        val clipboard = remember(system) { (system as? AndroidClipboard)?.let { TasksClipboard(it) { tasksNow } } ?: system }
        PlainKeyboard(plain) {
        CompositionLocalProvider(LocalClipboard provides clipboard) {
        Box(Modifier.onPlaced { top = it.positionInParent().y }) {
        BasicTextField(
            value = value,
            onTextLayout = { layout = it },
            visualTransformation = coloured,
            onValueChange = ::typed,
            textStyle = textStyle,
            cursorBrush = SolidColor(cursor),
            keyboardOptions = keyboardOptions,
            // a tap in the margin puts the cursor at the start of the line (reachIntoMargin)
            modifier = Modifier.reachIntoMargin().fillMaxWidth()
                .focusRequester(focusRequester)
                .onFocusChanged {
                    focused = it.isFocused
                }
                .onPreviewKeyEvent(::key)
                .semantics { contentDescription = description },
            decorationBox = { inner ->
                Box(Modifier.padding(start = WritingGutter)) {
                    if (value.text.isEmpty()) Text(placeholder, style = textStyle, color = placeholderColor)
                    // the marks' backgrounds, round, behind their words; what the Markdown draws under its text
                    // the text's whole width, not only its longest line's: a block drawn across it takes its taps
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .drawBehind {
                                layout?.let { l ->
                                    marks.forEach { drawMark(l, it, markPad) }
                                    // a key typed is laid out a frame later: until then, as the last layout drew it
                                    if (live != null && markdown != null) {
                                        val drawn = if (l.layoutInput.text.text == live.shown) (live to l).also { lastDrawn[0] = it }
                                        else lastDrawn[0] ?: (live to l)
                                        drawLiveMarkdown(drawn.first, drawn.second, markdown)
                                    }
                                }
                            }
                            // a tap on a to-do's box ticks it, and leaves the cursor where it is; one on a task opens it, and
                            // one on a diagram or a formula writes in it; a scroll starting there is left to the page
                            .pointerInput(markdown != null, sizes) {
                                if (markdown == null) return@pointerInput
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                    val l = layout ?: return@awaitEachGesture
                                    val shown = liveNow ?: return@awaitEachGesture
                                    val todo = todoAt(shown, l, down.position, this)
                                    if (todo != null) {
                                        down.consume()
                                        val up = waitForUpOrCancellation(PointerEventPass.Initial) ?: return@awaitEachGesture
                                        up.consume()
                                        change(latest.copy(text = tickedTodo(latest.text, todo.index)))
                                        return@awaitEachGesture
                                    }
                                    val s = sizes ?: return@awaitEachGesture
                                    val embed = embedAt(shown, l, down.position, s, this) ?: return@awaitEachGesture
                                    down.consume()
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Initial)
                                        val c = event.changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
                                        if (!c.pressed) {
                                            c.consume()
                                            if (embed.kind == LiveMarkdown.EmbedKind.Task) {
                                                val box = embedRect(shown, l, embed, s)?.let { r -> down.position.x < r.left + TaskBoxReach.toPx() } == true
                                                val tasks = tasksNow
                                                when {
                                                    tasks == null -> {}
                                                    box && tasks.doneOf(embed.info) != null -> tasks.toggle(embed.info)
                                                    else -> tasks.open(embed.info)
                                                }
                                            } else writeAt(shown.insideOf(embed))
                                            return@awaitEachGesture
                                        }
                                        if ((c.position - down.position).getDistance() > viewConfiguration.touchSlop) return@awaitEachGesture
                                    }
                                }
                            },
                    ) {
                        inner()
                        val l = layout
                        if (live != null && sizes != null && book != null && embeds != null && l != null) {
                            // a key typed is drawn a frame later: until then the parts drawn whole stay where the last
                            // layout put them, rather than going for a frame and coming back (a blink at each key)
                            val drawn = if (l.layoutInput.text.text == live.shown) (live to l).also { lastDrawn[0] = it }
                            else lastDrawn[0] ?: (live to l)
                            EmbedLayer(drawn.first, drawn.second, window.first, window.second, sizes, book, embeds.h)
                        }
                    }
                }
            },
        )
        val l = layout
        if (live != null && embeds != null && sizes != null && l != null) {
            LiveLayer(
                live, l, window.first, window.second, sizes, embeds, cell, picture, cellFocus,
                LiveHost(
                    TableHost(
                        typed = { goTo(it, asStep = false) },
                        // a cell that loses the keyboard says so of the text it was in, that may be another by now
                        select = { if (it.text == latest.text) goTo(it, asStep = false) },
                        change = { goTo(it, asStep = true) },
                        asText = { at ->
                            byHand[0] = true
                            asText++
                            runCatching { focusRequester.requestFocus() }
                            change(latest.copy(selection = TextRange(at)))
                        },
                        undo = { onUndo?.invoke() }, redo = { onRedo?.invoke() },
                        onFocus = { inCell = it },
                        onCell = { from, to -> cellAt[0] = from to to },
                    ),
                    select = { writeAt(it.start, it.end) },
                    resize = { e, width ->
                        val line = resizePicture(e.source, width)
                        goTo(FormattedText(latest.text.replaceRange(e.start, e.end, line), e.start, e.start + line.length), asStep = true)
                    },
                    copy = embeds.copy, fold = folds::set,
                ),
                rects,
            )
        }
        // the list of "/", by the line with the cursor: under it, or over it when there is more room there
        if (choices.isEmpty()) slashLine[0] = null
        else if (l != null && live != null && l.layoutInput.text.text == live.shown) {
            slashLine[0] = l.getCursorRect(live.toShown(value.selection.start).coerceIn(0, l.layoutInput.text.length))
        }
        slashLine[0]?.let { line ->
            val seen = scroll.value - top
            val below = scroll.viewportSize - (roomBottom - floatingTop()).coerceAtLeast(0f) - (line.bottom - seen)
            val above = line.top - seen
            val enough = with(density) { 220.dp.toPx() }
            val under = below >= enough || below >= above
            val room = with(density) { ((if (under) below else above).toDp() - 12.dp).coerceIn(96.dp, 320.dp) }
            SlashMenu(choices, lit.coerceIn(choices.indices), line, under, room, onDismiss = { slashStart = null }, onChoose = ::choose)
        }
        }
        }
        }
        // room under the text, enough for its last line to go up where writing is comfortable (comfortableScroll)
        val under = with(LocalDensity.current) { (scroll.viewportSize * 0.45f).toDp() }
        Spacer(Modifier.fillMaxWidth().height(maxOf(TAP_ROOM, under)))
    }
}

/**
 * The line shown as it is written, with its marks, while a text is: the one with the cursor, or where words are selected
 * within one paragraph. A selection of more leaves the lines as they are, so that nothing moves under the finger, and a
 * picture stays drawn.
 */
private class ShownLine {
    private var text: String? = null
    private var line: Int? = null

    fun of(text: String, selection: TextRange, writing: Boolean): IntRange? {
        if (!writing) line = null
        else if (selection.collapsed || text != this.text) line = LiveMarkdown.lineOf(text, selection.end)
        else {
            val start = text.lastIndexOf('\n', selection.min - 1) + 1
            val end = text.indexOf('\n', selection.min).let { if (it < 0) text.length else it }
            if (selection.max <= end + 1 && pictureLineAt(text, start) == null) line = LiveMarkdown.lineOf(text, selection.min)
        }
        this.text = text
        return line?.let { it..it }
    }
}

/** Which callouts were closed or opened by a tap while their note is written, each by where it starts in the text. */
@Stable
private class CalloutFolds {
    private var closed = HashMap<Int, Boolean>()
    private var text = ""
    var version by mutableIntStateOf(0)
        private set

    /** The text is [now]: the callouts tapped are where they are in it. */
    fun moved(now: String) {
        if (closed.isNotEmpty() && now != text) {
            val changes = textChanges(text, now)
            closed = closed.entries.associateTo(HashMap()) { (at, folded) -> placeAfter(changes, at + 1) - 1 to folded }
        }
        text = now
    }

    fun set(at: Int, folded: Boolean) {
        closed[at] = folded
        version++
    }

    /** Whether [c], which starts at [at], is closed: as it is written, unless a tap said otherwise. */
    fun folded(c: CalloutBox, at: Int): Boolean = closed[at] ?: (c.fold == '-')
}

/** A stretch of a text shown in [colour], on [background] with round corners. */
internal class TextMark(val range: IntRange, val colour: Color, val background: Color)

/** [m]'s background, a round box on each line it is on, a little wider than its words. */
private fun DrawScope.drawMark(l: TextLayoutResult, m: TextMark, pad: Float) {
    val n = l.layoutInput.text.length
    val start = m.range.first.coerceIn(0, n)
    val end = (m.range.last + 1).coerceIn(0, n)
    if (start >= end) return
    val first = l.getLineForOffset(start)
    val last = l.getLineForOffset(end - 1)
    for (line in first..last) {
        val left = if (line == first) l.getBoundingBox(start).left else l.getLineLeft(line)
        val right = if (line == last) l.getBoundingBox(end - 1).right else l.getLineRight(line)
        val top = l.getLineTop(line)
        val bottom = l.getLineBottom(line)
        // as tall as the letters, not the whole line's height
        val inset = (bottom - top) * 0.12f
        drawRoundRect(
            m.background, topLeft = Offset(left - pad, top + inset), size = Size(right - left + 2 * pad, bottom - top - 2 * inset),
            cornerRadius = CornerRadius(pad * 2.5f),
        )
    }
}

/** How long the cursor stays before the keyboard is told whether it is in code. */
private const val PLAIN_PAUSE_MS = 150L

/** The least room left under the text being written. */
private val TAP_ROOM = 48.dp

/**
 * What says whether the line being written in is comfortable: see [comfortableScroll]. The [text], and whether words
 * are [selecting], say whether it was written or only the selection moved.
 */
private data class Comfort(
    val focused: Boolean, val layout: TextLayoutResult?, val at: Int, val viewport: Int, val covered: Float,
    val text: String, val selecting: Boolean,
)
