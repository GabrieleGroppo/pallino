package com.gabriele.pallino.ui.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabriele.pallino.data.settings.SavedNoteFilter
import com.gabriele.pallino.logic.NO_TAG
import com.gabriele.pallino.logic.NoteContent
import com.gabriele.pallino.logic.NoteFilters
import com.gabriele.pallino.logic.NoteKind
import com.gabriele.pallino.logic.NotePin
import com.gabriele.pallino.ui.AppIcons
import com.gabriele.pallino.ui.theme.Ink

/**
 * The filters kept for the tab shown, at the top of the sheet of filters, looking as its other choices: a tap applies
 * one ([applied] is in [accent]), or takes it off; a long press renames or deletes it ([names] are those of all of
 * them, also not shown here). Nothing when none is kept: the sheet's Save filter makes one.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SavedFiltersChoice(
    saved: List<SavedNoteFilter>, applied: SavedNoteFilter?, names: List<String>, accent: Color, onAccent: Color, onAction: (NotesAction) -> Unit,
) {
    if (saved.isEmpty()) return
    var renaming by remember { mutableStateOf<SavedNoteFilter?>(null) }
    Column {
        Text("Saved", color = Ink.Muted, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            saved.forEach { f ->
                SavedFilterChip(
                    f, f == applied, accent, onAccent, onPick = { onAction(NotesAction.SavedFilterPicked(f.id)) }, onRename = { renaming = f },
                    onDelete = { onAction(NotesAction.SavedFilterDeleted(f.id)) },
                )
            }
        }
    }
    renaming?.let { f ->
        FilterNameDialog("Rename filter", f.name, taken = names - f.name, replaces = false, onDismiss = { renaming = null }) {
            onAction(NotesAction.SavedFilterRenamed(f.id, it))
            renaming = null
        }
    }
}

@Composable
private fun SavedFilterChip(
    f: SavedNoteFilter, on: Boolean, accent: Color, onAccent: Color, onPick: () -> Unit, onRename: () -> Unit, onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(14.dp)
    Box {
        Box(
            Modifier
                .height(44.dp)
                .clip(shape)
                .background(if (on) accent else Ink.Chip)
                .border(1.dp, if (on) accent else Ink.Outline.copy(alpha = 0.3f), shape)
                .combinedClickable(
                    role = Role.Button, onClickLabel = if (on) "Take off" else "Apply", onLongClickLabel = "Rename or delete",
                    onLongClick = { menu = true }, onClick = onPick,
                )
                .semantics { contentDescription = if (on) "Filter ${f.name}, selected" else "Filter ${f.name}" }
                .padding(horizontal = 18.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(f.name, color = if (on) onAccent else Ink.Text, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = MAX_CHIP_TEXT))
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = Ink.Elevated, shape = RoundedCornerShape(16.dp)) {
            DropdownMenuItem(
                text = { Text("Rename", color = Ink.Text) },
                leadingIcon = { Icon(AppIcons.Edit, null, tint = Ink.Muted, modifier = Modifier.size(20.dp)) },
                onClick = { menu = false; onRename() },
            )
            DropdownMenuItem(
                text = { Text("Delete", color = Ink.Danger) },
                leadingIcon = { Icon(AppIcons.Trash, null, tint = Ink.Danger, modifier = Modifier.size(20.dp)) },
                onClick = { menu = false; onDelete() },
            )
        }
    }
}

/** A chip's words go no wider than this, so that a long name doesn't take the row. */
private val MAX_CHIP_TEXT = 240.dp

/**
 * The name of a filter being kept or renamed. One of the names [taken] is replaced when it [replaces], said before
 * Save; otherwise it can't be saved.
 */
@Composable
internal fun FilterNameDialog(title: String, name: String, taken: List<String>, replaces: Boolean, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf(name) }
    val used = taken.any { it.equals(text.trim(), ignoreCase = true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Ink.Elevated,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text, onValueChange = { text = it }, label = { Text("Name") }, singleLine = true,
                    isError = used && !replaces, modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    when {
                        used && replaces -> "It takes the place of the filter with this name."
                        used -> "Another filter has this name."
                        else -> "It keeps what is chosen, in the tab it is made in. The space and the project are those shown."
                    },
                    color = Ink.Muted, fontSize = 13.sp, lineHeight = 18.sp,
                )
            }
        },
        confirmButton = { TextButton(onClick = { onSave(text.trim()) }, enabled = text.isNotBlank() && (!used || replaces)) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** What a filter could be called, from what it lets through: "Lists · #shopping". */
internal fun NoteFilters.suggestedName(): String = listOfNotNull(
    kind.label.takeIf { kind != NoteKind.Any },
    pin.label.takeIf { pin != NotePin.Any },
    when (tag) {
        null -> null
        NO_TAG -> "No tags"
        else -> "#$tag"
    },
    content.label.takeIf { content != NoteContent.Any },
).joinToString(" · ")
