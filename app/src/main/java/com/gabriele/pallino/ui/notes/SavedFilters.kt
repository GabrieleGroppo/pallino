package com.gabriele.pallino.ui.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabriele.pallino.data.settings.SavedNoteFilter
import com.gabriele.pallino.logic.NO_TAG
import com.gabriele.pallino.logic.NoteContent
import com.gabriele.pallino.logic.NoteFilters
import com.gabriele.pallino.logic.NoteKind
import com.gabriele.pallino.logic.NotePin
import com.gabriele.pallino.ui.AppIcons
import com.gabriele.pallino.ui.Pill
import com.gabriele.pallino.ui.theme.Header
import com.gabriele.pallino.ui.theme.Ink
import com.gabriele.pallino.ui.theme.HeaderSizes

/**
 * The filters kept, under the kinds of note: a tap applies one, or takes it off; a long press
 * renames or deletes it ([names] are those of all of them, also not shown here). The + at the end, alone when none is
 * kept, opens the sheet where one is made ([onNew]).
 */
@Composable
internal fun SavedFiltersRow(
    saved: List<SavedNoteFilter>, applied: SavedNoteFilter?, names: List<String>, h: Header, onAction: (NotesAction) -> Unit, onNew: () -> Unit,
) {
    var renaming by remember { mutableStateOf<SavedNoteFilter?>(null) }
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, bottom = HeaderSizes.chipsBottom - 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        saved.forEach { f ->
            SavedFilterChip(
                f, f == applied, h, onPick = { onAction(NotesAction.SavedFilterPicked(f.id)) }, onRename = { renaming = f },
                onDelete = { onAction(NotesAction.SavedFilterDeleted(f.id)) },
            )
        }
        Pill(
            onClick = onNew, background = h.fill, height = HeaderSizes.smallChip, startPad = 10.dp, endPad = if (saved.isEmpty()) 14.dp else 10.dp,
            modifier = Modifier.semantics { contentDescription = "New filter" },
        ) {
            Icon(AppIcons.Plus, null, tint = h.fg, modifier = Modifier.size(16.dp))
            if (saved.isEmpty()) Text("New filter", color = h.fg, fontSize = 14.sp, fontWeight = FontWeight.Medium)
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
private fun SavedFilterChip(f: SavedNoteFilter, on: Boolean, h: Header, onPick: () -> Unit, onRename: () -> Unit, onDelete: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val fg = if (on) h.onStrong else h.fg
    Box {
        Row(
            Modifier
                .height(HeaderSizes.smallChip)
                .clip(RoundedCornerShape(18.dp))
                .background(if (on) h.strong else h.fill)
                .combinedClickable(
                    role = Role.Button, onClickLabel = if (on) "Take off" else "Apply", onLongClickLabel = "Rename or delete",
                    onLongClick = { menu = true }, onClick = onPick,
                )
                .semantics { contentDescription = if (on) "Filter ${f.name}, selected" else "Filter ${f.name}" }
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(AppIcons.Filter, null, tint = fg, modifier = Modifier.size(14.dp))
            Text(f.name, color = fg, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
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
                        else -> "It keeps the type, pinned, tags and content. The space and the project are those shown."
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
