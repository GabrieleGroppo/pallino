package me.pallino.ui.notes

import android.annotation.SuppressLint
import androidx.compose.foundation.text.contextmenu.builder.TextContextMenuBuilderScope
import androidx.compose.foundation.text.contextmenu.builder.item
import androidx.compose.foundation.text.contextmenu.modifier.appendTextContextMenuComponents
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import me.pallino.logic.notes.FormatCommand
import me.pallino.logic.notes.FormatMark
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
import androidx.compose.runtime.SideEffect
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
import me.pallino.logic.notes.mergeText
import me.pallino.logic.notes.pictureLineAt
import me.pallino.logic.notes.withoutPicture
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Constraints
import kotlinx.coroutines.flow.debounce
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.runtime.derivedStateOf
import me.pallino.logic.notes.tickedTodo
import me.pallino.ui.WritingGutter
import me.pallino.ui.reachIntoMargin

/**
 * The text of a note being written, on its page.
 * One page that scrolls, the whole height for writing: the field is as tall as its text, and a tap anywhere under it
 * writes at the end. Writing stays comfortable ([comfortableScroll]): the line with the cursor is kept in the upper part of the
 * room left, clear of the keyboard and of what floats at the bottom ([floatingTop], in the window), as the text or the
 * room change; scrolling by hand is left alone, and so is the finger choosing where to write (words selected, the
 * cursor moved with a tap or its handle), so that both handles of a selection stay where the finger left them. What the bar over the keyboard writes goes through
 * [onValueChange] too, so the field doesn't know about it: the page puts its bar where it fits.
 */
@OptIn(kotlinx.coroutines.FlowPreview::class)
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
    /** With [markdown], the tasks and pictures drawn whole, and what is done with them. Null: they stay as they are written. */
    embeds: EmbedActions? = null,
    /** Bold and Italic beside Copy, where words are selected. Null: not offered. */
    onFormat: ((FormatCommand) -> Unit)? = null,
    readOnly: Boolean = false,
    onLockedTodo: (Int) -> Unit = {},
    /**
     * The text as it is now, for a page that changes it by itself: a key typed before the field is given that text is on
     * the one before, and goes in the new one instead of taking its place. Null: only the field changes it.
     */
    current: (() -> TextFieldValue)? = null,
) {
    // an item of a list being moved: the text with it where the finger has it now, written when it is left there
    var moving by remember { mutableStateOf<MovingItem?>(null) }
    @Suppress("NAME_SHADOWING")
    val value = moving?.value ?: value
    val scroll = rememberScrollState()
    var focused by remember { mutableStateOf(false) }
    // where the text is in the page, how it is laid out, and where the page's room ends in the window: where the cursor
    // is, and how much of the room the floating buttons take
    var top by remember { mutableFloatStateOf(0f) }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    var roomBottom by remember { mutableFloatStateOf(0f) }
    val guard = with(LocalDensity.current) { 24.dp.toPx() }
    val latest by rememberUpdatedState(value)
    // the text the field has: the last it was given, then the last it said
    val held = remember { arrayOf(value.text) }
    SideEffect { held[0] = value.text }
    val floating by rememberUpdatedState(floatingTop)
    // the text rendered, the lines with the cursor as they are written
    val revealed = if (markdown != null && !readOnly && focused && moving == null) remember(value.text, value.selection) {
        LiveMarkdown.lineOf(value.text, value.selection.min)..LiveMarkdown.lineOf(value.text, value.selection.max)
    } else null
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val lineHeight = with(density) { textStyle.lineHeight.toPx() }
    // the page's width until the text is laid out: the window's, without its margins
    val screenWidth = LocalWindowInfo.current.containerSize.width
    val captionStyle = CaptionStyle
    val sizes = if (embeds != null && markdown != null) remember(density, lineHeight) {
        EmbedSizes(density, lineHeight, page = screenWidth - with(density) { 40.dp.toPx() }) { words, page ->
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
    // the text rendered and its layout, the last time they went together: where the parts drawn whole are
    val lastDrawn = remember { arrayOfNulls<Pair<LiveMarkdown, TextLayoutResult>>(1) }
    val live = if (markdown != null) remember(value.text, revealed, version) { LiveMarkdown.of(value.text, revealed, room) } else null
    val liveNow by rememberUpdatedState(live)
    // the tasks drawn in the text: a tap on one's box ticks it, on the rest opens it
    val tasksNow by rememberUpdatedState(LocalNoteTasks.current)
    // in code, a keyboard that corrects nothing
    var plain by remember { mutableStateOf(false) }
    LaunchedEffect(readOnly) {
        snapshotFlow { if (!readOnly && focused) latest.text to latest.selection.start else null }
            .debounce(PLAIN_PAUSE_MS)
            .collect { at -> plain = at != null && inPlainBlock(at.first, at.second) }
    }
    LaunchedEffect(scroll, readOnly) {
        if (readOnly) return@LaunchedEffect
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
    if (!readOnly && focused) LaunchedEffect(value.text, value.selection) {
        val off = offTasks(value)
        if (off != value) change(off)
    }
    fun writeAtTheEnd() {
        embeds?.selection?.at = null
        change(latest.copy(selection = TextRange(latest.text.length)))
        runCatching { focusRequester.requestFocus() }
    }
    val haptic = LocalHapticFeedback.current
    val openLink = rememberLinkOpener()
    val onFormatNow by rememberUpdatedState(onFormat)

    /** The item taken by its mark follows the finger, from [down], until it is left where it goes. */
    suspend fun AwaitPointerEventScope.move(item: MovingItem, down: PointerInputChange) {
        val before = latest
        val edge = 56.dp.toPx()
        var y = down.position.y
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        moving = item
        try {
            while (true) {
                val event = withTimeoutOrNull(FRAME_MS) { awaitPointerEvent(PointerEventPass.Initial) }
                if (event != null) {
                    val c = event.changes.firstOrNull { it.id == down.id } ?: return
                    if (c.isConsumed) return
                    c.consume()
                    y = c.position.y
                    if (!c.pressed) break
                }
                // near the top or the bottom of the room, the page goes on under the finger
                val inRoom = y + top - scroll.value
                val by = if (inRoom < edge) -edge / 8 else if (inRoom > scroll.viewportSize - edge) edge / 8 else 0f
                if (by != 0f) y += scroll.dispatchRawDelta(by)
                val laid = layout ?: continue
                moving?.follow(y, liveNow ?: continue, laid)?.let {
                    moving = it
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                }
            }
            val after = moving?.value
            moving = null
            if (after != null && after.text != before.text) change(after)
        } finally {
            moving = null
        }
    }

    /**
     * The taps the drawing takes before the text does: one on a to-do's box ticks it, and leaves the cursor where it is; one
     * on a task or a picture opens or selects it; one on a link opens it, while nothing is being written. An item's mark held is
     * moved. A scroll starting on any of them is left to the page.
     */
    fun Modifier.fingers() = pointerInput(markdown != null, sizes, readOnly) {
        if (markdown == null) return@pointerInput
        val gutter = Offset(WritingGutter.toPx(), 0f)
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val at = down.position - gutter
            val l = layout ?: return@awaitEachGesture
            val shown = liveNow ?: return@awaitEachGesture
            val pictures = embedsNow?.selection
            // the handles of the picture selected: dragged, it is made narrower or wider
            val chosen = pictures?.at?.let { place -> shown.embeds.firstOrNull { it.drawn && it.kind == LiveMarkdown.EmbedKind.Picture && it.start == place } }
            if (chosen != null && sizes != null) embedRect(shown, l, chosen)?.let { block ->
                val side = pictureHandleAt(sizes.pictureRect(chosen, block), at, this)
                if (side != 0) {
                    down.consume()
                    val width = dragPictureWidth(down, side, block.width, chosen.width) { sizes.resize(chosen, it) }
                    if (width != null && width != chosen.width) embedsNow?.resize?.invoke(chosen.start, width)
                    return@awaitEachGesture
                }
            }
            val todo = todoAt(shown, l, at, this)
            val item = if (readOnly) null else MovingItem.markAt(latest, shown, l, at, this)
            if (todo != null || item != null) {
                down.consume()
                when (holdOf(down, holds = item != null)) {
                    Hold.Held -> move(item!!, down)
                    Hold.Lifted -> if (todo != null) {
                        if (readOnly) onLockedTodo(todo.index) else change(latest.copy(text = tickedTodo(latest.text, todo.index)))
                    } else {
                        change(latest.copy(selection = TextRange(item!!.wordsAt)))
                        runCatching { focusRequester.requestFocus() }
                    }
                    Hold.Left -> {}
                }
                return@awaitEachGesture
            }
            val embed = if (sizes != null) embedAt(shown, l, at, this) else null
            if (embed == null) {
                val link = if (focused && !readOnly) null else linkAt(shown, l, at)
                if (link != null) {
                    down.consume()
                    if (holdOf(down, holds = false) == Hold.Lifted) openLink(link)
                } else if (pictures?.at != null && waitForUpOrCancellation(PointerEventPass.Initial) != null) pictures.at = null // a tap anywhere else leaves the picture
                return@awaitEachGesture
            }
            down.consume()
            if (holdOf(down, holds = false) != Hold.Lifted) return@awaitEachGesture
            pictures?.at = embed.start.takeIf { !readOnly && embed.kind == LiveMarkdown.EmbedKind.Picture }
            val tasks = tasksNow
            if (embed.kind == LiveMarkdown.EmbedKind.Task && tasks != null) {
                val box = embedRect(shown, l, embed)?.let { r -> at.x < r.left + TaskBoxReach.toPx() } == true
                if (box && tasks.doneOf(embed.info) != null) tasks.toggle(embed.info) else tasks.open(embed.info)
            }
        }
    }
    // a tap anywhere in the room the text leaves writes at its end: the text itself takes its own taps first
    Column(
        modifier.onGloballyPositioned { roomBottom = it.boundsInWindow().bottom }
            .pointerInput(readOnly) { if (!readOnly) detectTapGestures { writeAtTheEnd() } }
            .verticalScroll(scroll),
    ) {
        val coloured = if (live != null && markdown != null) remember(live, markdown) { LiveMarkdownLook(live, revealed, markdown) }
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
        // A legacy block becomes a plain checklist item on the clipboard.
        val system = LocalClipboard.current
        @SuppressLint("VisibleForTests")
        val clipboard = remember(system) { (system as? AndroidClipboard)?.let { TasksClipboard(it) { tasksNow } } ?: system }
        PlainKeyboard(plain) {
        CompositionLocalProvider(LocalClipboard provides clipboard) {
        BasicTextField(
            value = value,
            readOnly = readOnly,
            onTextLayout = { layout = it },
            visualTransformation = coloured,
            onValueChange = change@{ v ->
                val before = held[0]
                held[0] = v.text
                val now = if (readOnly || moving != null) null else current?.invoke()
                if (now != null && now.text != before) {
                    onValueChange(offTasks(v.become(mergeText(before, v.text, now.text))))
                    return@change
                }
                if (readOnly) {
                    if (v.text == latest.text) onValueChange(v)
                    return@change
                }
                if (moving != null) return@change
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
                        return@change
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
                // the lines further in or out, as on the web: the keyboard doesn't leave the text
                .onPreviewKeyEvent { e ->
                    val format = onFormatNow
                    if (format == null || e.key != Key.Tab || e.isAltPressed || e.isCtrlPressed || e.isMetaPressed) return@onPreviewKeyEvent false
                    if (e.type == KeyEventType.KeyDown) format(FormatCommand.Indent(more = !e.isShiftPressed))
                    true
                }
                .focusRequester(focusRequester)
                .onFocusChanged {
                    focused = it.isFocused
                    onFocusChanged(it.isFocused)
                }
                .semantics {
                    contentDescription = description
                    // what a finger does by holding an item's mark, for TalkBack: with the item the cursor is on
                    if (!readOnly && markdown != null) customActions = listOf(false to "Move the list item up", true to "Move the list item down").map { (down, label) ->
                        CustomAccessibilityAction(label) { MovingItem.at(latest, latest.selection.start)?.step(down)?.let { change(it.value) } != null }
                    }
                }
                .then(if (onFormat != null) Modifier.appendTextContextMenuComponents { if (!latest.selection.collapsed) marks(onFormatNow) } else Modifier),
            decorationBox = { inner ->
                Box(Modifier.fingers().padding(start = WritingGutter)) {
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
                                        moving?.let { m ->
                                            if (drawn.first.text != m.value.text) return@let
                                            val top = drawn.second.topOf(drawn.first, m.from)
                                            val pad = 8.dp.toPx()
                                            drawRoundRect(
                                                markdown.text.copy(alpha = 0.1f), Offset(-WritingGutter.toPx() + pad, top),
                                                Size(size.width + WritingGutter.toPx(), drawn.second.bottomOf(drawn.first, m.to) - top), CornerRadius(pad),
                                            )
                                        }
                                        drawLiveMarkdown(drawn.first, drawn.second, markdown)
                                    }
                                }
                            },
                    ) {
                        inner()
                        val l = layout
                        if (live != null && sizes != null && embeds != null && l != null) {
                            // a key typed is drawn a frame later: until then the parts drawn whole stay where the last
                            // layout put them, rather than going for a frame and coming back (a blink at each key)
                            val drawn = if (l.layoutInput.text.text == live.shown) (live to l).also { lastDrawn[0] = it }
                            else lastDrawn[0] ?: (live to l)
                            EmbedLayer(drawn.first, drawn.second, window.first, window.second, sizes, embeds)
                        }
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

/** The address of the link at [position] of [layout], none past the end of its line. */
private fun linkAt(live: LiveMarkdown, layout: TextLayoutResult, position: Offset): String? {
    if (layout.layoutInput.text.text != live.shown || position.y > layout.size.height) return null
    val line = layout.getLineForVerticalPosition(position.y)
    if (position.x !in layout.getLineLeft(line)..layout.getLineRight(line)) return null
    return live.linkAt(live.toWritten(layout.getOffsetForPosition(position)))
}

/** The styles that can be given to the words selected, in the menu Android shows over them. */
private fun TextContextMenuBuilderScope.marks(onFormat: ((FormatCommand) -> Unit)?) {
    listOf(FormatMark.Bold, FormatMark.Italic).forEach { mark ->
        item(mark, mark.name) {
            onFormat?.invoke(FormatCommand.Mark(mark))
            close()
        }
    }
}

/** How often an item held still is looked at again: the page may be scrolling under it. */
private const val FRAME_MS = 16L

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
