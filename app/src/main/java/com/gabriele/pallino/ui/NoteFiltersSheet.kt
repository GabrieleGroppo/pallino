package com.gabriele.pallino.ui

import com.gabriele.pallino.ui.theme.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabriele.pallino.data.Project
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.logic.*

/** The same choices and feedback as Tasks, with fields that belong to notes. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NoteFiltersSheet(
    filters: NoteFilters, projects: List<Project>, tags: List<String>, space: Space?, count: Int,
    onChange: (NoteFilters) -> Unit, onDismiss: () -> Unit,
) {
    val accent = space?.main ?: Ink.Accent
    val onAccent = if (space == null) Ink.OnAccent else Color.White
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Ink.Elevated) {
        Column(Modifier.fillMaxWidth().heightIn(max = 650.dp).navigationBarsPadding().padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Filters", color = Ink.Text, fontSize = 22.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                Pill(onClick = { onChange(NoteFilters()) }, background = Color.Transparent) { Text("Reset", color = Ink.Text) }
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                FilterChoices("Type", NoteKind.entries.map { it.label to it }, filters.kind, accent, onAccent) { onChange(filters.copy(kind = it)) }
                FilterChoices("Pinned", NotePin.entries.map { it.label to it }, filters.pin, accent, onAccent) { onChange(filters.copy(pin = it)) }
                FilterChoices("Project", listOf("Any" to null, "No project" to NO_PROJECT) + projects.map { it.name to it.id.value },
                    filters.project, accent, onAccent) { onChange(filters.copy(project = it)) }
                FilterChoices("Tags", listOf("Any" to null, "No tags" to NO_TAG) + tags.map { "#$it" to it },
                    filters.tag, accent, onAccent) { onChange(filters.copy(tag = it)) }
                FilterChoices("Content", NoteContent.entries.map { it.label to it }, filters.content, accent, onAccent) { onChange(filters.copy(content = it)) }
            }
            Pill(onClick = onDismiss, background = accent, height = 52.dp, modifier = Modifier.fillMaxWidth()) {
                Text("Show $count " + if (count == 1) "note" else "notes", color = onAccent, fontSize = 16.sp, fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 12.dp))
            }
        }
    }
}
