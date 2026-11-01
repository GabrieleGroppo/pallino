package com.gabriele.pallino.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

private val shortcutToken = Regex("(?:^|(?<=\\s))@([a-zA-Z]*)$")
private val noteShortcuts = linkedMapOf(
    "date" to DateTimeFormatter.ISO_LOCAL_DATE,
    "datetime" to DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"),
)

@Composable
internal fun NoteShortcuts(value: TextFieldValue, onChange: (TextFieldValue) -> Unit) {
    if (!value.selection.collapsed) return
    val cursor = value.selection.start
    val match = shortcutToken.find(value.text.substring(0, cursor)) ?: return
    val options = noteShortcuts.filterKeys { it.startsWith(match.groupValues[1], ignoreCase = true) }
    if (options.isEmpty()) return
    Row {
        options.forEach { (name, formatter) ->
            TextButton(onClick = {
                val insertion = LocalDateTime.now().format(formatter)
                val start = match.range.first
                val text = value.text.replaceRange(start, cursor, insertion)
                onChange(TextFieldValue(text, TextRange(start + insertion.length)))
            }) { Text("@$name") }
        }
    }
}
