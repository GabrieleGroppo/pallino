package com.gabriele.pallino.ui.notes

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.ai.AiExtraction
import com.gabriele.pallino.data.tasks.Proposed
import com.gabriele.pallino.logic.TaskParse
import com.gabriele.pallino.ui.tasks.TaskEditor
import com.gabriele.pallino.ui.theme.main
import com.gabriele.pallino.logic.tasks.durationLabel
import com.gabriele.pallino.ui.tasks.TaskEditor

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
                            Row(Modifier.fillMaxWidth().padding(start = if (proposal.isSubtask) 20.dp else 0.dp, end = 8.dp)) {
                                Checkbox(checked = index !in skipped, onCheckedChange = { skipped = if (it) skipped - index else skipped + index })
                                Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                                    Text(proposal.task.title)
                                    val replaces = proposal.replaces
                                    if (replaces != null) {
                                        Text("Update · " + proposalChanges(replaces, proposal.task).joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                                    } else {
                                        val details = proposalDetails(proposal.task)
                                        if (details.isNotEmpty()) Text(details.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                                        proposal.task.desc.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                                    }
                                    proposal.evidence?.let { Text("“$it”", style = MaterialTheme.typography.bodySmall) }
                                    if (replaces == null) ParentChoice(index, candidates, onAction)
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
                ) { Text(saveLabel(picked.count { candidates[it].replaces == null }, picked.count { candidates[it].replaces != null })) }
            }
        }
    }
    // every field of the task, in the editor the task's own page uses; space and project are the note's
    editing?.let { index ->
        candidates.getOrNull(index)?.let { proposal ->
            Dialog(
                onDismissRequest = { editing = null },
                properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
            ) {
                TaskEditor(
                    proposal.task, projects = emptyList(), places = state.placeNames, spaces = listOf(space),
                    onSave = { onAction(NoteAction.ProposalEdited(index, proposal.copy(task = it))); editing = null },
                    onCancel = { editing = null },
                )
            }
        }
    }
}

/**
 * Whether the proposal is a task or a subtask of an earlier top-level one, or of the note's task it was found under;
 * offered only when there is a choice. Making a task with subtasks into a subtask turns those into tasks (the
 * ViewModel does it).
 */
@Composable
private fun ParentChoice(index: Int, candidates: List<Proposed>, onAction: (NoteAction) -> Unit) {
    val proposal = candidates[index]
    val parents = candidates.take(index).withIndex().filter { (i, p) -> !p.isSubtask && p.replaces == null && i != proposal.parent }
    if (!proposal.isSubtask && parents.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }) {
            Text((proposal.parent?.let { candidates[it].task } ?: proposal.under)?.let { "Subtask of ${it.title}" } ?: "Make it a subtask")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (proposal.isSubtask) DropdownMenuItem(text = { Text("Top-level task") }, onClick = {
                open = false
                onAction(NoteAction.ProposalEdited(index, proposal.copy(parent = null, under = null)))
            })
            parents.forEach { (i, p) ->
                DropdownMenuItem(text = { Text(p.task.title) }, onClick = {
                    open = false
                    onAction(NoteAction.ProposalEdited(index, proposal.copy(parent = i, under = null)))
                })
            }
        }
    }
}

/** "Create 2 tasks", "Update 1 task", "Create 2, update 1". */
internal fun saveLabel(creates: Int, updates: Int): String {
    fun tasks(n: Int) = "$n " + if (n == 1) "task" else "tasks"
    return when {
        updates == 0 -> "Create ${tasks(creates)}"
        creates == 0 -> "Update ${tasks(updates)}"
        else -> "Create $creates, update $updates"
    }
}

/** What a change to a task of the note would change, from [old] to [new], each as "Field: before → after". */
internal fun proposalChanges(old: Task, new: Task): List<String> {
    fun at(day: java.time.LocalDate?, time: String) = day?.let { "$it" + time.ifEmpty { null }?.let { t -> " $t" }.orEmpty() } ?: time.ifEmpty { "none" }
    fun prio(p: Int) = TaskParse.PRIO_NAMES[p]?.takeIf { p in 1..3 } ?: "none"
    fun change(field: String, before: String, after: String) = "$field: $before → $after".takeIf { before != after }
    return listOfNotNull(
        change("Title", old.title, new.title),
        change("Planned", at(old.day, old.time), at(new.day, new.time)),
        change("Due", at(old.deadline, old.deadlineTime), at(new.deadline, new.deadlineTime)),
        change("Priority", prio(old.prio), prio(new.prio)),
        change("Assigned", old.who.ifEmpty { "nobody" }, new.who.ifEmpty { "nobody" }),
        change("At", old.location.ifEmpty { "nowhere" }, new.location.ifEmpty { "nowhere" }),
        change("Repeats", old.recurrence?.label ?: "never", new.recurrence?.label ?: "never"),
        when {
            old.reminders == new.reminders -> null
            old.reminders.size != new.reminders.size -> "Reminders: ${old.reminders.size} → ${new.reminders.size}"
            else -> "Reminders changed"
        },
        "Description: ${new.desc}".takeIf { old.desc != new.desc },
    )
}

/** What a proposal would save besides its title, to check before creating it: only what is there. */
internal fun proposalDetails(task: Task): List<String> = listOfNotNull(
    task.day?.let { "Planned: $it" + task.time.ifEmpty { null }?.let { time -> " $time" }.orEmpty() },
    task.deadline?.let { "Due: $it" + task.deadlineTime.ifEmpty { null }?.let { time -> " $time" }.orEmpty() },
    task.duration?.let { "Takes " + durationLabel(it) },
    TaskParse.PRIO_NAMES[task.prio]?.takeIf { task.prio in 1..3 }?.let { "Priority: $it" },
    task.who.ifEmpty { null }?.let { "@$it" },
    task.location.ifEmpty { null }?.let { "At $it" },
    task.tags.takeIf { it.isNotEmpty() }?.joinToString(" ") { "#$it" },
    task.recurrence?.label,
    task.reminders.size.takeIf { it > 0 }?.let { if (it == 1) "1 reminder" else "$it reminders" },
)
