package com.gabriele.pallino.logic.notes

import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.TaskId
import com.gabriele.pallino.data.ai.AiExtraction
import com.gabriele.pallino.data.ai.AiProvider
import com.gabriele.pallino.data.ai.AiStep
import com.gabriele.pallino.data.ai.ExtractionMode
import com.gabriele.pallino.data.settings.SettingsRepository
import com.gabriele.pallino.data.tasks.Proposed
import com.gabriele.pallino.data.tasks.TaskRepository
import com.gabriele.pallino.logic.extractTasks
import com.gabriele.pallino.logic.TaskParse
import java.time.Clock
import java.time.LocalDateTime
import java.util.Locale
import kotlinx.coroutines.flow.first

class ExtractNoteTasks(
    private val settings: SettingsRepository,
    private val tasks: TaskRepository,
    private val ai: AiProvider?,
    private val clock: Clock,
) {
    private val dateMention = Regex("\\b(?:${TaskParse.DW})\\b", RegexOption.IGNORE_CASE)

    suspend operator fun invoke(note: Note, places: List<String>, rules: Boolean = false): NoteExtraction {
        val preferences = settings.observeSettings().first()
        val now = LocalDateTime.now(clock)
        val existing = tasks.observeTasks().first()
        if (note.isTemplate) return NoteExtraction.Ready(emptyList())
        if (rules || preferences.extractionMode == ExtractionMode.Rules) {
            return NoteExtraction.Ready(extractTasks(note, existing, places, preferences.dayParts, now))
        }
        val engine = preferences.aiEngine(AiStep.TaskExtraction)
        return when (val result = ai?.extractTasks(engine, note.title + "\n" + note.body, now.toLocalDate(), clock.zone) ?: AiExtraction.Unavailable) {
            is AiExtraction.Success -> {
                val known = existing.filter { it.noteId == note.id }.map { it.title.trim().lowercase(Locale.ROOT) }.toMutableSet()
                val proposals = mutableListOf<Proposed>()
                val remap = mutableMapOf<Int, Int>()
                result.tasks.forEachIndexed { index, candidate ->
                    if (known.add(candidate.title.trim().lowercase(Locale.ROOT))) {
                        remap[index] = proposals.size
                        // A single explicit date in the exact source quote can be checked deterministically.
                        // This corrects small models confusing today/tomorrow without changing which actions AI found.
                        val parsed = TaskParse(candidate.evidence, now = now, dayParts = preferences.dayParts)
                        val singleDate = dateMention.findAll(candidate.evidence).count() == 1
                        val grounded = if (singleDate) parsed.toTask(note.space) else null
                        val day = when {
                            grounded != null && parsed.dateWord != null -> grounded.day
                            grounded != null && parsed.deadlineWord != null -> null
                            else -> candidate.day
                        }
                        val deadline = if (grounded != null && parsed.deadlineWord != null) grounded.deadline else candidate.deadline
                        proposals += Proposed(
                            Task(TaskId.new(), note.space, candidate.title, day = day, deadline = deadline, noteId = note.id, projectId = note.projectId),
                            candidate.parent?.let(remap::get), candidate.evidence,
                        )
                    }
                }
                NoteExtraction.Ready(proposals)
            }
            else -> NoteExtraction.Problem(result)
        }
    }
}
