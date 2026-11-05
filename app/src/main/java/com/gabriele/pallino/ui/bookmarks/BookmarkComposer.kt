package com.gabriele.pallino.ui.bookmarks

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabriele.pallino.data.bookmarks.BookmarkPreview
import com.gabriele.pallino.logic.bookmarks.BookmarkMarkdown
import com.gabriele.pallino.ui.Pill
import com.gabriele.pallino.ui.theme.Header

/**
 * A bookmark being written: its address, the site's preview, the notes. Nothing is asked of the site while the address
 * is typed: [onUrlLeft] says when a link was pasted or the address left (Done, or another field), [onPreview] when the
 * pill was tapped. The pill is there only while there is a preview to load, or to try again.
 */
@Composable
fun BookmarkComposer(
    url: TextFieldValue, onUrl: (TextFieldValue) -> Unit,
    notes: TextFieldValue, onNotes: (TextFieldValue) -> Unit,
    preview: BookmarkPreview?, busy: Boolean, failed: Boolean, h: Header,
    onPreview: () -> Unit, onUrlLeft: () -> Unit, modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        BasicTextField(
            value = url,
            onValueChange = { new ->
                // more than a key at once: pasted
                val pasted = new.text.length - url.text.length > 1
                onUrl(new)
                if (pasted) onUrlLeft()
            },
            singleLine = true,
            textStyle = TextStyle(color = h.fg, fontSize = 17.sp), cursorBrush = SolidColor(h.fg),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onUrlLeft(); defaultKeyboardAction(ImeAction.Done) }),
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { if (focused && !it.isFocused) onUrlLeft(); focused = it.isFocused }
                .semantics { contentDescription = "Bookmark URL" },
            decorationBox = { inner -> Box { if (url.text.isEmpty()) Text("https://…", color = h.fg.copy(alpha = 0.6f), fontSize = 17.sp); inner() } },
        )
        if (busy || failed || (preview == null && BookmarkMarkdown.url(url.text) != null)) {
            Pill(onClick = if (busy) null else onPreview, background = h.fill, height = 38.dp, startPad = 14.dp, endPad = 14.dp) {
                Text(
                    when {
                        busy -> "Loading preview…"
                        failed -> "No preview · Try again"
                        else -> "Load preview"
                    },
                    color = h.fg, fontSize = 14.sp,
                )
            }
        }
        preview?.let { BookmarkWebPreview(it, h.fg) }
        BasicTextField(
            value = notes, onValueChange = onNotes,
            textStyle = TextStyle(color = h.fg, fontSize = 17.sp, lineHeight = 25.sp), cursorBrush = SolidColor(h.fg),
            modifier = Modifier.fillMaxWidth().heightIn(min = 70.dp).semantics { contentDescription = "Bookmark notes" },
            decorationBox = { inner -> Box { if (notes.text.isEmpty()) Text("Add a note…", color = h.fg.copy(alpha = 0.6f), fontSize = 17.sp); inner() } },
        )
    }
}
