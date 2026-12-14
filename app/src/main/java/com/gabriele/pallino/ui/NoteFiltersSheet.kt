package com.gabriele.pallino.ui

import com.gabriele.pallino.ui.theme.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabriele.pallino.data.Project
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.logic.*
import com.gabriele.pallino.data.settings.SavedNoteFilter
import com.gabriele.pallino.ui.notes.FilterNameDialog
import com.gabriele.pallino.ui.notes.NotesAction
import com.gabriele.pallino.ui.notes.SavedFiltersChoice
import com.gabriele.pallino.ui.notes.suggestedName

/**
 * The filters kept, in Notes: [saved] (those of the tab shown) at the top of the sheet, one a tap away ([applied] is the
 * one applied), and the filters of the sheet kept under a name from its bottom ([onSave]). [names] are those of all
 * the filters kept; [already], the filters as they are now are one of them.
 */
internal class FilterSaving(
    val names: List<String>, val already: Boolean, val onSave: (String) -> Unit,
    val saved: List<SavedNoteFilter> = emptyList(), val applied: SavedNoteFilter? = null, val onAction: (NotesAction) -> Unit = {},
)

/**
 * The same choices and feedback as Tasks, with fields that belong to notes; with [saving], they can be kept. In a [tab]
 * of Notes the tab is the type: the bookmarks' filters have no checklists to look at, Reset keeps the tab.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NoteFiltersSheet(
    filters: NoteFilters, projects: List<Project>, tags: List<String>, space: Space?, count: Int,
    onChange: (NoteFilters) -> Unit, onDismiss: () -> Unit, saving: FilterSaving? = null, tab: NoteKind? = null,
) {
    val bookmarks = tab == NoteKind.Bookmarks
    var naming by rememberSaveable { mutableStateOf(false) }
    val accent = space?.main ?: Ink.Accent
    val onAccent = if (space == null) Ink.OnAccent else Color.White
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Ink.Elevated) {
        Column(Modifier.fillMaxWidth().heightIn(max = 650.dp).navigationBarsPadding().padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Filters" + if (bookmarks) " · Bookmarks" else "", color = Ink.Text, fontSize = 22.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                Pill(onClick = { onChange(NoteFilters(kind = tab ?: NoteKind.Any)) }, background = Color.Transparent) { Text("Reset", color = Ink.Text) }
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                if (saving != null) SavedFiltersChoice(saving.saved, saving.applied, saving.names, accent, onAccent, saving.onAction)
                if (tab == null) FilterChoices("Type", NoteKind.entries.map { it.label to it }, filters.kind, accent, onAccent) { onChange(filters.copy(kind = it)) }
                FilterChoices("Pinned", NotePin.entries.map { it.label to it }, filters.pin, accent, onAccent) { onChange(filters.copy(pin = it)) }
                FilterChoices("Project", listOf("Any" to null, "No project" to NO_PROJECT) + projects.map { it.name to it.id.value },
                    filters.project, accent, onAccent) { onChange(filters.copy(project = it)) }
                FilterChoices("Tags", listOf("Any" to null, "No tags" to NO_TAG) + tags.map { "#$it" to it },
                    filters.tag, accent, onAccent) { onChange(filters.copy(tag = it)) }
                if (!bookmarks) FilterChoices("Content", NoteContent.entries.map { it.label to it }, filters.content, accent, onAccent) { onChange(filters.copy(content = it)) }
            }
            val show = "Show $count " + if (bookmarks) { if (count == 1) "bookmark" else "bookmarks" } else if (count == 1) "note" else "notes"
            // what is kept isn't the project, nor the tab: with nothing else chosen there is nothing to keep
            val canSave = saving != null && !saving.already && (if (tab != null) filters.anyInTab else filters.copy(project = null).any)
            // in Notes Save filter is always there, where a filter is made: off until there is something to keep
            if (saving == null) Pill(onClick = onDismiss, background = accent, height = 52.dp, modifier = Modifier.fillMaxWidth()) {
                Text(show, color = onAccent, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(horizontal = 12.dp))
            } else Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SheetButton(show, true, true, accent, onAccent, Modifier.weight(1f), onDismiss)
                SheetButton("Save filter", false, canSave, accent, onAccent, Modifier.weight(1f)) { naming = true }
            }
        }
    }
    if (naming && saving != null) FilterNameDialog("Save filter", (if (tab != null) filters.copy(kind = NoteKind.Any) else filters).suggestedName(), saving.names, replaces = true, onDismiss = { naming = false }) {
        naming = false
        saving.onSave(it)
        onDismiss()
    }
}

/** One of two buttons at the bottom of the sheet: the [main] one is filled, the other outlined. */
@Composable
private fun SheetButton(text: String, main: Boolean, enabled: Boolean, accent: Color, onAccent: Color, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(26.dp)
    Box(
        modifier
            .height(52.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.4f }
            .clip(shape)
            .then(if (main) Modifier.background(accent) else Modifier.border(1.dp, Ink.Outline, shape))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = if (main) onAccent else Ink.Text, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}
