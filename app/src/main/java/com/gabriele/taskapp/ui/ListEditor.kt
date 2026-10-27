package com.gabriele.taskapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabriele.taskapp.logic.ListItem
import com.gabriele.taskapp.logic.listBody
import com.gabriele.taskapp.logic.listItems

/**
 * A list being written: its items, each with an id so that its field keeps the focus while others come and go.
 * There is always one empty item at the end, where the next one is written. The note keeps the list as
 * Markdown to-dos ([body]), so everything else (preview, cards, export, Extract tasks) reads it as it is.
 */
class ListDraft(body: String) {
    inner class Entry(val id: Long, text: String, done: Boolean) {
        var text by mutableStateOf(TextFieldValue(text, TextRange(text.length)))
        var done by mutableStateOf(done)
        val focus = FocusRequester()
    }

    private var nextId = 0L
    val items = mutableStateListOf<Entry>()

    /** The item that takes the focus as soon as it is on screen. */
    var focusId by mutableStateOf<Long?>(null)

    init {
        listItems(body).forEach { items += Entry(nextId++, it.text, it.done) }
        keepEmptyLast()
    }

    private fun entry(text: String = "") = Entry(nextId++, text, false)

    private fun keepEmptyLast() {
        if (items.lastOrNull()?.text?.text?.isEmpty() != true) items += entry()
    }

    fun isLast(e: Entry) = items.lastOrNull() === e

    /** The list as note text. */
    fun body(): String = listBody(items.map { ListItem(it.text.text, it.done) })

    /** Puts the cursor in the empty item at the end. */
    fun focusEnd() {
        focusId = items.last().id
    }

    /** Text typed in [e]; lines pasted at once become one item each. */
    fun edit(e: Entry, v: TextFieldValue) {
        val i = items.indexOf(e)
        if (i < 0) return
        if ('\n' in v.text) {
            val lines = v.text.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
            e.text = (lines.firstOrNull() ?: "").let { TextFieldValue(it, TextRange(it.length)) }
            val more = lines.drop(1).map { entry(it) }
            items.addAll(i + 1, more)
            more.lastOrNull()?.let { focusId = it.id }
        } else {
            e.text = v
        }
        keepEmptyLast()
    }

    /** Enter: the cursor goes to a new item right after [e] (or to the empty one already there). */
    fun next(e: Entry) {
        val i = items.indexOf(e)
        if (i < 0) return
        val below = items.getOrNull(i + 1)
        focusId = when {
            e.text.text.isBlank() -> below?.id ?: return
            below != null && below.text.text.isEmpty() -> below.id
            else -> entry().also { items.add(i + 1, it) }.id
        }
    }

    /** Backspace on an empty item: it goes, and the cursor goes to the end of the item above. */
    fun removeEmpty(e: Entry): Boolean {
        val i = items.indexOf(e)
        if (i <= 0 || e.text.text.isNotEmpty()) return false
        val above = items[i - 1]
        above.text = above.text.copy(selection = TextRange(above.text.text.length))
        if (!isLast(e)) items.removeAt(i)
        focusId = above.id
        return true
    }

    /** An empty item that has been left (not the one at the end) goes away. */
    fun dropIfEmpty(e: Entry): Boolean = !isLast(e) && e.text.text.isBlank() && items.remove(e)

    fun toggle(e: Entry) {
        if (e.text.text.isNotBlank()) e.done = !e.done
    }
}

/**
 * The list editor: a row per item, its tick and its text. Enter goes to the next item, Backspace on an empty item
 * removes it; the empty row at the end ("Add item") is where the next one is written. [onChange] gets the list as
 * note text after every change.
 */
@Composable
fun ListEditor(draft: ListDraft, h: Header, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val style = TextStyle(color = h.fg, fontSize = 17.sp, lineHeight = 25.sp)
    Column(modifier.verticalScroll(rememberScrollState())) {
        draft.items.forEach { e ->
            key(e.id) { ItemRow(draft, e, h, style, onChange) }
        }
    }
}

@Composable
private fun ItemRow(draft: ListDraft, e: ListDraft.Entry, h: Header, style: TextStyle, onChange: (String) -> Unit) {
    val last = draft.isLast(e)
    var hadFocus by remember { mutableStateOf(false) }
    LaunchedEffect(draft.focusId) {
        if (draft.focusId == e.id) {
            draft.focusId = null
            runCatching { e.focus.requestFocus() }
        }
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        // the tick, as in the note's preview; the empty row at the end has a + and puts the cursor there
        Box(
            Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(8.dp))
                .then(
                    if (last) {
                        Modifier.clickable(onClickLabel = "Add an item") { draft.focusId = e.id }
                    } else {
                        Modifier
                            .toggleable(value = e.done, role = Role.Checkbox) {
                                draft.toggle(e)
                                onChange(draft.body())
                            }
                            .semantics { contentDescription = e.text.text }
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (last) {
                Icon(AppIcons.Plus, null, tint = h.fg.copy(alpha = 0.7f), modifier = Modifier.size(18.dp))
            } else {
                Box(
                    Modifier
                        .size(20.dp)
                        .background(if (e.done) h.fg else Color.Transparent, RoundedCornerShape(6.dp))
                        .border(2.dp, h.fg, RoundedCornerShape(6.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (e.done) Icon(AppIcons.CheckBold, null, tint = h.bg, modifier = Modifier.size(14.dp))
                }
            }
        }
        BasicTextField(
            value = e.text,
            onValueChange = {
                draft.edit(e, it)
                onChange(draft.body())
            },
            singleLine = true,
            textStyle = if (e.done) style.copy(color = h.fg.copy(alpha = 0.8f), textDecoration = TextDecoration.LineThrough) else style,
            cursorBrush = SolidColor(h.fg),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
            keyboardActions = KeyboardActions(onNext = { draft.next(e) }),
            modifier = Modifier
                .weight(1f)
                .focusRequester(e.focus)
                .onFocusChanged {
                    if (it.isFocused) {
                        hadFocus = true
                    } else if (hadFocus) {
                        hadFocus = false
                        if (draft.dropIfEmpty(e)) onChange(draft.body())
                    }
                }
                .onPreviewKeyEvent { ev ->
                    val gone = ev.type == KeyEventType.KeyDown && ev.key == Key.Backspace && draft.removeEmpty(e)
                    if (gone) onChange(draft.body())
                    gone
                },
            // the gap after the tick and the row's height are part of the field: a tap there puts the cursor in it
            decorationBox = { inner ->
                Box(Modifier.padding(start = 10.dp, top = 6.dp, bottom = 6.dp)) {
                    if (last && e.text.text.isEmpty()) Text("Add item", style = style.copy(color = h.fg.copy(alpha = 0.7f)))
                    inner()
                }
            },
        )
    }
}

/** The ☑ by a note's title: turns its text into a list, and back. */
@Composable
fun ListToggle(on: Boolean, h: Header, onClick: () -> Unit, modifier: Modifier = Modifier) {
    RoundIconButton(
        AppIcons.Todo,
        if (on) "List, on: back to text" else "Make it a list",
        onClick,
        modifier = modifier,
        size = 36.dp,
        iconSize = 18.dp,
        background = if (on) h.strong else h.fill,
        tint = if (on) h.onStrong else h.fg,
    )
}
