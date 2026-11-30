package com.gabriele.pallino.ui.notes

import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.gabriele.pallino.ui.WritingGutter
import com.gabriele.pallino.ui.reachIntoMargin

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
                if (c.selecting || !(jump || wrote)) return@collect
                suspend fun settle(jump: Boolean) {
                    val laid = layout ?: return
                    // words selected in the meantime (the frames waited below) are left alone too
                    if (!latest.selection.collapsed) return
                    val line = laid.getCursorRect(latest.selection.end.coerceIn(0, laid.layoutInput.text.length))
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
    val change by rememberUpdatedState(onValueChange)
    fun writeAtTheEnd() {
        change(latest.copy(selection = TextRange(latest.text.length)))
        runCatching { focusRequester.requestFocus() }
    }
    // a tap anywhere in the room the text leaves writes at its end: the text itself takes its own taps first
    Column(
        modifier.onGloballyPositioned { roomBottom = it.boundsInWindow().bottom }
            .pointerInput(Unit) { detectTapGestures { writeAtTheEnd() } }
            .verticalScroll(scroll),
    ) {
        BasicTextField(
            value = value,
            onTextLayout = { layout = it },
            onValueChange = onValueChange,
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
                    inner()
                }
            },
        )
        // room under the text, enough for its last line to go up where writing is comfortable (comfortableScroll)
        val under = with(LocalDensity.current) { (scroll.viewportSize * 0.45f).toDp() }
        Spacer(Modifier.fillMaxWidth().height(maxOf(TAP_ROOM, under)))
    }
}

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
