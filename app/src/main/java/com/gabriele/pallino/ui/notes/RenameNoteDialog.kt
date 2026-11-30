package com.gabriele.pallino.ui.notes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.gabriele.pallino.ui.theme.Ink

/**
 * A note's name, from its menu: what it is called where it has to be named in one line (the file it is saved as, a
 * task's note, Search's matches), never shown over its text. [name] is the one given, empty when it is taken from the
 * text ([fromText], shown in its place): left empty, it follows the text again. A template's name is its "@" shortcut.
 */
@Composable
internal fun RenameNoteDialog(
    kind: String,
    name: String,
    fromText: String,
    template: Boolean,
    onDismiss: () -> Unit,
    onRename: (String) -> Unit,
) {
    // the cursor at the end of the name, in a field that has the focus: written over, or emptied to follow the text
    var field by remember { mutableStateOf(TextFieldValue(name, TextRange(name.length))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename $kind") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    (if (template) "Its name is what you type after @ to insert it in a note."
                    else "The name isn’t shown over the text: it is the file’s name when you save it, and how Search and tasks call it.") +
                        " Left empty, it follows the text: “$fromText”.",
                    color = Ink.Muted,
                )
                // as the app's other names are written: a label, no placeholder or supporting text
                OutlinedTextField(
                    value = field,
                    onValueChange = { field = it },
                    label = { Text("Name") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { onRename(field.text) }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onRename(field.text) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
