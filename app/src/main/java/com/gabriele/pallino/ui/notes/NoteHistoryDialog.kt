package com.gabriele.pallino.ui.notes

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gabriele.pallino.data.notes.NoteVersion
import com.gabriele.pallino.ui.theme.Ink
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** The history of a note's text, as a dialog over the note; closes itself once a version is restored. */
@Composable
fun NoteHistoryRoute(factory: ViewModelProvider.Factory, key: String, onDone: () -> Unit) {
    val viewModel: NoteHistoryViewModel = viewModel(key = key, factory = factory)
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state.restored) { if (state.restored) onDone() }
    NoteHistoryDialog(state, viewModel::onAction, onDone)
}

private val WHEN = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)

private fun NoteVersion.line(): String {
    val at = WHEN.format(writtenAt.atZone(ZoneId.systemDefault()))
    val who = author?.let { " by $it" } ?: ""
    return if (lost) "Written$who on $at; a later change was kept instead" else "Written$who on $at; replaced later"
}

@Composable
fun NoteHistoryDialog(state: NoteHistoryUiState, onAction: (NoteHistoryAction) -> Unit, onDismiss: () -> Unit) {
    val open = state.open
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(open?.title?.ifBlank { "Untitled" } ?: "History") },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    open != null -> {
                        Text(open.line(), color = Ink.Muted, fontSize = 13.sp)
                        Text(open.body.orEmpty(), fontSize = 14.sp)
                    }
                    state.loading -> Text("Asking Pallino Cloud…", color = Ink.Muted)
                    state.versions.isEmpty() && state.problem == null -> Text(
                        "No earlier texts yet. When a change replaces this one, or two phones write it at once, Pallino Cloud keeps the other here.",
                        fontSize = 14.sp,
                    )
                    else -> state.versions.forEach { v ->
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                .clickable(role = Role.Button) { onAction(NoteHistoryAction.Open(v.id)) }
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                        ) {
                            Text(v.title.ifBlank { "Untitled" }, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                            Text(v.line(), color = Ink.Muted, fontSize = 13.sp)
                        }
                    }
                }
                state.problem?.let { Text(it, color = Ink.Danger, fontSize = 14.sp) }
            }
        },
        confirmButton = {
            if (open != null) TextButton(enabled = !state.loading, onClick = { onAction(NoteHistoryAction.Restore(open.id)) }) { Text("Restore") }
            else TextButton(onClick = onDismiss) { Text("Done") }
        },
        dismissButton = { if (open != null) TextButton(onClick = { onAction(NoteHistoryAction.Back) }) { Text("Back") } },
    )
}
