package com.gabriele.pallino.ui.bookmarks

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabriele.pallino.data.bookmarks.BookmarkPreview
import com.gabriele.pallino.ui.Pill
import com.gabriele.pallino.ui.theme.Header

@Composable
fun BookmarkComposer(
    url: TextFieldValue, onUrl: (TextFieldValue) -> Unit,
    notes: TextFieldValue, onNotes: (TextFieldValue) -> Unit,
    preview: BookmarkPreview?, busy: Boolean, problem: String?, h: Header,
    onPreview: () -> Unit, modifier: Modifier = Modifier,
) {
    Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        BasicTextField(
            value = url, onValueChange = onUrl, singleLine = true,
            textStyle = TextStyle(color = h.fg, fontSize = 17.sp), cursorBrush = SolidColor(h.fg),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Bookmark URL" },
            decorationBox = { inner -> Box { if (url.text.isEmpty()) Text("https://…", color = h.fg.copy(alpha = 0.6f), fontSize = 17.sp); inner() } },
        )
        Pill(onClick = if (busy) null else onPreview, background = h.fill, height = 38.dp, startPad = 14.dp, endPad = 14.dp) {
            Text(if (busy) "Loading preview…" else "Load web preview", color = h.fg, fontSize = 14.sp)
        }
        problem?.let { Text(it, color = h.fg, fontSize = 13.sp) }
        preview?.let { BookmarkWebPreview(it, h.fg) }
        BasicTextField(
            value = notes, onValueChange = onNotes,
            textStyle = TextStyle(color = h.fg, fontSize = 17.sp, lineHeight = 25.sp), cursorBrush = SolidColor(h.fg),
            modifier = Modifier.fillMaxWidth().heightIn(min = 70.dp).semantics { contentDescription = "Bookmark notes" },
            decorationBox = { inner -> Box { if (notes.text.isEmpty()) Text("Add a note…", color = h.fg.copy(alpha = 0.6f), fontSize = 17.sp); inner() } },
        )
    }
}
