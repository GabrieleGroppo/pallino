package me.pallino.ui.notes

import android.annotation.SuppressLint
import me.pallino.logic.notes.caretOffTaskLines
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.AndroidClipboard
import androidx.compose.ui.platform.LocalClipboard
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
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
import androidx.compose.ui.unit.dp
import me.pallino.logic.notes.LiveMarkdown
import me.pallino.logic.notes.inPlainBlock
import me.pallino.logic.notes.pictureLineAt
import me.pallino.logic.notes.withoutPicture
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Constraints
import me.pallino.logic.notes.noteLists
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.runtime.derivedStateOf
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
     * With [markdown], code, diagrams, formulas and tables drawn whole, opened by a tap in an editor of their own:
     * what that does. Null: they stay as they are written.
     */
    embeds: EmbedActions? = null,
    /**
     * With [markdown], a button beside each list (the to-dos ticked out of all, or a handle) that opens it in a panel of
     * its own: what that does. Null: no buttons.
     */
    lists: ListActions? = null,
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
    // the text rendered, the lines with the cursor as they are written
    val revealed = if (markdown != null && focused) remember(value.text, value.selection) {
        LiveMarkdown.lineOf(value.text, value.selection.min)..LiveMarkdown.lineOf(value.text, value.selection.max)
    } else null
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    // the parts drawn whole: their formulas measured a few at a time, the room kept for each
    val book = if (embeds != null && markdown != null) rememberFormulaBook(markdown.text, textStyle.fontSize) else null
    val lineHeight = with(density) { textStyle.lineHeight.toPx() }
    // the page's width until the text is laid out: the window's, without its margins
    val screenWidth = LocalWindowInfo.current.containerSize.width
    val captionStyle = CaptionStyle
    val sizes = if (book != null) remember(book, density, lineHeight) {
        EmbedSizes(book, density, lineHeight, page = screenWidth - with(density) { 40.dp.toPx() }) { words, page ->
            measurer.measure(words, captionStyle, constraints = Constraints(maxWidth = page.toInt().coerceAtLeast(1))).size.height.toFloat()
        }
    } else null
    if (sizes != null && embeds != null) {
        val page = layout?.layoutInput?.constraints?.takeIf { it.hasBoundedWidth }?.maxWidth ?: 0
        LaunchedEffect(sizes, page, embeds.sizes) { sizes.know(page.toFloat(), embeds.sizes) }
    }
    val room: ((LiveMarkdown.Embed) -> Int)? = if (sizes != null && embeds != null) ({ e -> if (e.kind in embeds.only) sizes.room(e) else 0 }) else null
    val embedsNow by rememberUpdatedState(embeds)
    // the picture selected isn't there any more: taken away, or the text over it changed
    val picked = embeds?.selection?.at
    if (picked != null) LaunchedEffect(picked, value.text) { if (pictureLineAt(value.text, picked)?.start != picked) embeds.selection.at = null }
    val version = sizes?.version ?: 0
    // the selection: a formula in a line it takes in is written out, the others stay drawn
    val touching = if (revealed != null) value.selection.min..value.selection.max else null
    val lastLive = remember { arrayOfNulls<LiveMarkdown>(1) }
    // the text rendered and its layout, the last time they went together: where the parts drawn whole are
    val lastDrawn = remember { arrayOfNulls<Pair<LiveMarkdown, TextLayoutResult>>(1) }
    // the formula touched, by the rendering of this same text: read again only when it changes, not at each move
    val touched = remember(value.text, touching) {
        lastLive[0]?.takeIf { it.text == value.text && touching != null }?.embeds
            ?.firstOrNull { it.kind == LiveMarkdown.EmbedKind.Formula && touching!!.first < it.end && touching.last > it.start }?.start ?: -1
    }
    val live = if (markdown != null) remember(value.text, revealed, version, touched) {
        LiveMarkdown.of(value.text, revealed, room, touching).also { lastLive[0] = it }
    } else null
    val liveNow by rememberUpdatedState(live)
    // the tasks drawn in the text: a tap on one's box ticks it, on the rest opens it
    val tasksNow by rememberUpdatedState(LocalNoteTasks.current)
    // the lists of the text, and their buttons where the text is laid out
    val written = if (live != null && lists != null) remember(value.text) { noteLists(value.text) } else emptyList()
    // the buttons drawn last stay while a key typed has not been laid out yet: they don't blink at each key
    val lastButtons = remember { arrayOf<List<ListButton>>(emptyList()) }
    val buttons = if (live != null && lists != null) remember(live, layout, written, measurer, density) {
        (layout?.let { listButtons(live, it, written, measurer, density) } ?: lastButtons[0]).also { lastButtons[0] = it }
    } else emptyList()
    val buttonsNow by rememberUpdatedState(buttons)
    val listsNow by rememberUpdatedState(lists)
    // a formula's room: the figure space kept for it, as wide as the formula
    val keptWidth = remember(textStyle, measurer) { measurer.measure(LiveMarkdown.KEPT.toString(), textStyle).size.width.toFloat().coerceAtLeast(1f) }
    // in code and formulas, a keyboard that corrects nothing
    var plain by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        snapshotFlow { if (focused) latest.text to latest.selection.start else null }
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
                focused, layout, latest.selection.end, scroll.viewportSize, (roomBottom - floating()).coerceAtLeast(0f),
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
                // a picture made narrower is what is being looked at, not the cursor
                if (c.selecting || !(jump || wrote) || embedsNow?.selection?.at != null) return@collect
                suspend fun settle(jump: Boolean) {
                    val laid = layout ?: return
                    // words selected in the meantime (the frames waited below) are left alone too
                    if (!latest.selection.collapsed) return
                    val at = liveNow?.toShown(latest.selection.end) ?: latest.selection.end
                    val line = laid.getCursorRect(at.coerceIn(0, laid.layoutInput.text.length))
                    val covered = (roomBottom - floating()).coerceAtLeast(0f)
                    comfortableScroll(top + line.top, top + line.bottom, scroll.value, scroll.viewportSize, covered, guard, jump)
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
        if (focused) return@LaunchedEffect
        val shown = (liveNow?.toShown(at) ?: at).coerceIn(0, laid.layoutInput.text.length)
        val line = laid.getLineForOffset(shown)
        val y = top + laid.getLineTop(line) - (laid.getLineBottom(line) - laid.getLineTop(line))
        scroll.scrollTo(y.toInt().coerceIn(0, scroll.maxValue))
    }
    val change by rememberUpdatedState(onValueChange)
    /**
     * [v] with its cursor off the tasks and the pictures drawn whole, which have nothing written in them: on a line where words go (the
     * text gets an empty one after a task that ends it). As it is when tasks aren't drawn whole, or words are selected.
     */
    fun offTasks(v: TextFieldValue): TextFieldValue {
        if (markdown == null || embeds == null || !v.selection.collapsed) return v
        val (text, at) = caretOffTaskLines(v.text, v.selection.start) ?: return v
        return v.copy(text = text, selection = TextRange(at))
    }
    // the cursor put on a task by the page (a task just made there, the note opened where it was left): off it too
    if (focused) LaunchedEffect(value.text, value.selection) {
        val off = offTasks(value)
        if (off != value) change(off)
    }
    fun writeAtTheEnd() {
        embeds?.selection?.at = null
        change(latest.copy(selection = TextRange(latest.text.length)))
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
        BasicTextField(
            value = value,
            onTextLayout = { layout = it },
            visualTransformation = coloured,
            onValueChange = { v ->
                // a key that would break a part drawn whole takes it all, or leaves it be
                val shown = liveNow
                val kept = shown?.keptWhole(latest.text, v.text, v.selection.start)
                val pictures = embeds?.selection
                if (pictures != null && (v.text != latest.text || v.selection != latest.selection)) {
                    val selected = pictures.at
                    // Backspace by a picture selects it, and once more takes it away, as on the web
                    if (selected != null && v.text.length == latest.text.length - 1) {
                        val text = withoutPicture(latest.text, selected)
                        pictures.at = null
                        onValueChange(offTasks(TextFieldValue(text, TextRange(selected.coerceAtMost(text.length)))))
                        return@BasicTextField
                    }
                    pictures.at = shown?.takeIf { kept != null && kept.first == latest.text }?.pictureBy(v.selection.start)?.start
                }
                onValueChange(offTasks(if (kept == null) v else TextFieldValue(kept.first, TextRange(kept.second))))
            },
            textStyle = textStyle,
            cursorBrush = SolidColor(cursor),
            keyboardOptions = keyboardOptions,
            // a tap in the margin puts the cursor at the start of the line (reachIntoMargin)
            modifier = Modifier.reachIntoMargin().fillMaxWidth().onPlaced { top = it.positionInParent().y }
                .focusRequester(focusRequester)
                .onFocusChanged {
                    focused = it.isFocused
                    onFocusChanged(it.isFocused)
                }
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
                            // a tap on a to-do's box ticks it, and leaves the cursor where it is; one on a part drawn
                            // whole opens it (or copies the code, on its corner), where a scroll starting there is left
                            // to the page
                            .pointerInput(markdown != null, sizes) {
                                if (markdown == null) return@pointerInput
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                    val l = layout ?: return@awaitEachGesture
                                    val shown = liveNow ?: return@awaitEachGesture
                                    // the handles of the picture selected: dragged, it is made narrower or wider
                                    val chosen = embedsNow?.selection?.at?.let { at ->
                                        shown.embeds.firstOrNull { it.drawn && it.kind == LiveMarkdown.EmbedKind.Picture && it.start == at }
                                    }
                                    if (chosen != null && sizes != null) embedRect(shown, l, chosen, sizes)?.let { block ->
                                        val side = pictureHandleAt(sizes.pictureRect(chosen, block), down.position, this)
                                        if (side != 0) {
                                            down.consume()
                                            val width = dragPictureWidth(down, side, block.width, chosen.width) { sizes.resize(chosen, it) }
                                            if (width != null && width != chosen.width) embedsNow?.resize?.invoke(chosen.start, width)
                                            return@awaitEachGesture
                                        }
                                    }
                                    // a list's button opens its panel
                                    val listActions = listsNow
                                    val button = if (listActions != null) listButtonAt(buttonsNow, down.position, this) else null
                                    if (listActions != null && button != null) {
                                        down.consume()
                                        while (true) {
                                            val event = awaitPointerEvent(PointerEventPass.Initial)
                                            val c = event.changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
                                            if (!c.pressed) {
                                                c.consume()
                                                listActions.open(button.list)
                                                return@awaitEachGesture
                                            }
                                            if ((c.position - down.position).getDistance() > viewConfiguration.touchSlop) return@awaitEachGesture
                                        }
                                    }
                                    val todo = todoAt(shown, l, down.position, this)
                                    if (todo != null) {
                                        down.consume()
                                        val up = waitForUpOrCancellation(PointerEventPass.Initial) ?: return@awaitEachGesture
                                        up.consume()
                                        change(latest.copy(text = tickedTodo(latest.text, todo.index)))
                                        return@awaitEachGesture
                                    }
                                    val s = sizes ?: return@awaitEachGesture
                                    val actions = embeds ?: return@awaitEachGesture
                                    val found = embedAt(shown, l, down.position, s, this)
                                    if (found?.first?.kind != LiveMarkdown.EmbedKind.Picture && actions.selection.at != null) {
                                        // a tap anywhere else leaves the picture; a scroll doesn't
                                        if (found == null) {
                                            if (waitForUpOrCancellation(PointerEventPass.Initial) != null) actions.selection.at = null
                                            return@awaitEachGesture
                                        }
                                    }
                                    val (embed, copy) = found ?: return@awaitEachGesture
                                    down.consume()
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Initial)
                                        val c = event.changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
                                        if (!c.pressed) {
                                            c.consume()
                                            if (embed.kind == LiveMarkdown.EmbedKind.Picture) {
                                                embedsNow?.selection?.at = embed.start
                                                return@awaitEachGesture
                                            }
                                            embedsNow?.selection?.at = null
                                            if (embed.kind == LiveMarkdown.EmbedKind.Task) {
                                                val box = embedRect(shown, l, embed, s)?.let { r -> down.position.x < r.left + TaskBoxReach.toPx() } == true
                                                val tasks = tasksNow
                                                when {
                                                    tasks == null -> {}
                                                    box && tasks.doneOf(embed.info) != null -> tasks.toggle(embed.info)
                                                    else -> tasks.open(embed.info)
                                                }
                                            } else if (copy) actions.copy(embed.source) else actions.open(embed)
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
                            EmbedLayer(drawn.first, drawn.second, window.first, window.second, sizes, book, embeds)
                        }
                        if (lists != null && buttons.isNotEmpty()) ListButtonLayer(buttons, lists.h, lists.open)
                    }
                }
            },
        )
        }
        }
        // room under the text, enough for its last line to go up where writing is comfortable (comfortableScroll)
        val under = with(LocalDensity.current) { (scroll.viewportSize * 0.45f).toDp() }
        Spacer(Modifier.fillMaxWidth().height(maxOf(TAP_ROOM, under)))
    }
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
