package com.gabriele.pallino.ui.notes

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.border
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.ai.AiExtraction
import com.gabriele.pallino.data.tasks.Proposed
import com.gabriele.pallino.logic.TaskParse
import com.gabriele.pallino.ui.theme.main
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ExtractSheet(state: NoteUiState, space: Space, onAction: (NoteAction) -> Unit) {
    val candidates = state.candidates.orEmpty()
    var skipped by remember { mutableStateOf(setOf<Int>()) }
    var editing by remember { mutableStateOf<Int?>(null) }
    ModalBottomSheet(
        onDismissRequest = { onAction(NoteAction.CandidatesDismissed) },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Tasks from this note", style = MaterialTheme.typography.titleLarge)
            if (state.extracting) {
                ExtractionWaitingMascot(space.main, inCloud = state.extractingInCloud)
            }
            state.extractionProblem?.let { problem ->
                Text(when (problem) {
                    AiExtraction.ModelMissing -> "The selected model is not downloaded. Download it in Profile → AI."
                    AiExtraction.Unavailable -> "Local AI is unavailable on this device."
                    is AiExtraction.InputTooLong -> "This note exceeds the AI limit of ${problem.maxUtf8Bytes} UTF-8 bytes, including its title. Shorten it or use rules."
                    AiExtraction.InvalidResponse -> "The model returned an invalid response. Review is unavailable; try again."
                    AiExtraction.KeyMissing -> "Task extraction runs in the cloud: add your Google AI Studio key in Profile → AI."
                    AiExtraction.KeyRejected -> "Google AI Studio didn't accept your key. Change it in Profile → AI."
                    AiExtraction.RateLimited -> "Your Google AI Studio key is over its quota for now. Try again later or use rules."
                    AiExtraction.Offline -> "Couldn't reach Google AI Studio. Check the connection and try again."
                    is AiExtraction.Success, AiExtraction.Failed -> "Extraction failed. Try again or use rules."
                })
                Row {
                    TextButton(onClick = { onAction(NoteAction.ExtractTasks) }) { Text("Try again") }
                    TextButton(onClick = { onAction(NoteAction.ExtractWithRules) }) { Text("Use rules") }
                }
            }
            if (state.extractionStale) {
                Text("Note changed. Extract again before saving.", color = MaterialTheme.colorScheme.error)
                TextButton(onClick = { skipped = emptySet(); onAction(NoteAction.ExtractTasks) }) { Text("Extract again") }
            }
            if (state.candidates != null) {
                if (candidates.isEmpty()) Text("No new actions found.")
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    candidates.forEachIndexed { index, proposal ->
                        Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.medium) {
                            Row(Modifier.fillMaxWidth().padding(start = if (proposal.parent == null) 0.dp else 20.dp, end = 8.dp)) {
                                Checkbox(checked = index !in skipped, onCheckedChange = { skipped = if (it) skipped - index else skipped + index })
                                Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                                    Text(proposal.task.title)
                                    proposal.parent?.let { Text("Subtask of ${candidates[it].task.title}", style = MaterialTheme.typography.labelSmall) }
                                    val details = proposalDetails(proposal.task)
                                    if (details.isNotEmpty()) Text(details.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                                    proposal.task.desc.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                                    proposal.evidence?.let { Text("“$it”", style = MaterialTheme.typography.bodySmall) }
                                    TextButton(onClick = { editing = index }) { Text("Edit proposal ${index + 1}") }
                                }
                            }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { onAction(NoteAction.CandidatesDismissed) }) { Text("Cancel") }
                val picked = candidates.indices.filter { it !in skipped }
                if (picked.isNotEmpty()) Button(
                    onClick = { onAction(NoteAction.CreateTasks(picked)) },
                    enabled = !state.extractionStale && !state.extracting,
                    colors = ButtonDefaults.buttonColors(containerColor = space.main),
                ) { Text("Create ${picked.size} " + if (picked.size == 1) "task" else "tasks") }
            }
        }
    }
    editing?.let { index ->
        candidates.getOrNull(index)?.let { proposal ->
            EditProposal(index, proposal, candidates, onDismiss = { editing = null }) {
                onAction(NoteAction.ProposalEdited(index, it)); editing = null
            }
        }
    }
}

@Composable
internal fun EditProposal(index: Int, proposal: Proposed, candidates: List<Proposed>, onDismiss: () -> Unit, onSave: (Proposed) -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            ProposalEditor(index, proposal, candidates, onDismiss, onSave)
        }
    }
}

@Composable
internal fun ProposalEditor(index: Int, proposal: Proposed, candidates: List<Proposed>, onDismiss: () -> Unit, onSave: (Proposed) -> Unit) {
    var title by remember(proposal) { mutableStateOf(proposal.task.title) }
    var day by remember(proposal) { mutableStateOf(proposal.task.day?.toString().orEmpty()) }
    var deadline by remember(proposal) { mutableStateOf(proposal.task.deadline?.toString().orEmpty()) }
    var parent by remember(proposal) { mutableStateOf(proposal.parent) }
    var choosingParent by remember { mutableStateOf(false) }
    fun date(value: String) = value.takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    val valid = title.isNotBlank() && title.length <= 300 && (day.isBlank() || date(day) != null) && (deadline.isBlank() || date(deadline) != null)
    Column(Modifier.fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Edit proposed task", style = MaterialTheme.typography.titleLarge)
        Column(Modifier.fillMaxWidth().heightIn(max = 400.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ProposalField("Title", title, { title = it })
            ProposalField("Planned date (YYYY-MM-DD)", day, { day = it }, day.isNotBlank() && date(day) == null)
            ProposalField("Deadline (YYYY-MM-DD)", deadline, { deadline = it }, deadline.isNotBlank() && date(deadline) == null)
            Box {
                TextButton(onClick = { choosingParent = true }) {
                    Text(parent?.let { "Subtask of ${candidates[it].task.title}" } ?: "Top-level task")
                }
                DropdownMenu(expanded = choosingParent, onDismissRequest = { choosingParent = false }) {
                    DropdownMenuItem(text = { Text("Top-level task") }, onClick = { parent = null; choosingParent = false })
                    candidates.take(index).forEachIndexed { i, p ->
                        if (p.parent == null) DropdownMenuItem(text = { Text(p.task.title) }, onClick = { parent = i; choosingParent = false })
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onDismiss) { Text("Cancel") }
            TextButton(enabled = valid, onClick = {
                onSave(proposal.copy(task = proposal.task.copy(title = title.trim(), day = date(day), deadline = date(deadline)), parent = parent))
            }) { Text("Save proposal") }
        }
    }
}

@Composable
private fun ProposalField(label: String, value: String, onChange: (String) -> Unit, invalid: Boolean = false) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium)
        BasicTextField(
            value, onChange, singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = label }
                .border(1.dp, if (invalid) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline, MaterialTheme.shapes.small)
                .padding(12.dp),
        )
        if (invalid) Text("Use YYYY-MM-DD or leave empty", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    }
}

/** What a proposal would save besides its title, to check before creating it: only what is there. */
internal fun proposalDetails(task: Task): List<String> = listOfNotNull(
    task.day?.let { "Planned: $it" + task.time.ifEmpty { null }?.let { time -> " $time" }.orEmpty() },
    task.deadline?.let { "Due: $it" + task.deadlineTime.ifEmpty { null }?.let { time -> " $time" }.orEmpty() },
    TaskParse.PRIO_NAMES[task.prio]?.takeIf { task.prio in 1..3 }?.let { "Priority: $it" },
    task.who.ifEmpty { null }?.let { "@$it" },
    task.location.ifEmpty { null }?.let { "At $it" },
    task.tags.takeIf { it.isNotEmpty() }?.joinToString(" ") { "#$it" },
    task.recurrence?.label,
    task.reminders.size.takeIf { it > 0 }?.let { if (it == 1) "1 reminder" else "$it reminders" },
)
