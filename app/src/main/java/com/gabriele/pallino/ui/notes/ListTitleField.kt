package com.gabriele.pallino.ui.notes

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import com.gabriele.pallino.ui.WritingGutter
import com.gabriele.pallino.ui.reachIntoMargin

/**
 * A list's title, over its items, on its page and on Add. A note has none, as its text says what it is; a list's items
 * alone don't. Left empty, the list takes one from its items ([fromItems], shown in transparency; "Title" while there
 * is none) and it keeps following them. Its #tags are written here. Next goes on to the items ([onNext]).
 */
@Composable
internal fun ListTitleField(
    value: TextFieldValue,
    fromItems: String,
    style: TextStyle,
    cursor: Color,
    modifier: Modifier = Modifier,
    onFocusChanged: (Boolean) -> Unit = {},
    onNext: (() -> Unit)? = null,
    onValueChange: (TextFieldValue) -> Unit,
) {
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = style,
        cursorBrush = SolidColor(cursor),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            imeAction = if (onNext != null) ImeAction.Next else ImeAction.Default,
        ),
        keyboardActions = KeyboardActions(onNext = { onNext?.invoke() }),
        // a tap in the margin puts the cursor at the start of the line (reachIntoMargin)
        modifier = modifier.reachIntoMargin().fillMaxWidth()
            .onFocusChanged { onFocusChanged(it.isFocused) }
            .semantics { contentDescription = "List title" },
        decorationBox = { inner ->
            Box(Modifier.padding(start = WritingGutter)) {
                if (value.text.isEmpty()) {
                    val none = fromItems.isBlank()
                    Text(
                        if (none) "Title" else fromItems,
                        style = style.copy(color = style.color.copy(alpha = if (none) 0.8f else 0.5f)),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                inner()
            }
        },
    )
}
