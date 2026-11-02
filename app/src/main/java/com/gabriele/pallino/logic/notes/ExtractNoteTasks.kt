package com.gabriele.pallino.logic.notes

import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.TaskId
import com.gabriele.pallino.data.capTags
import com.gabriele.pallino.data.ai.AiEngine
import com.gabriele.pallino.data.ai.AiExtraction
import com.gabriele.pallino.data.ai.AiProvider
import com.gabriele.pallino.data.ai.AiStep
import com.gabriele.pallino.data.ai.ExtractionMode
import com.gabriele.pallino.data.ai.TaskExtractionRequest
import com.gabriele.pallino.data.settings.SettingsRepository
import com.gabriele.pallino.data.spaces.SpaceRepository
import com.gabriele.pallino.data.tasks.Proposed
import com.gabriele.pallino.data.tasks.TaskRepository
import com.gabriele.pallino.logic.extractTasks
import com.gabriele.pallino.logic.TaskParse
import com.gabriele.pallino.logic.formatTime
import java.time.Clock
import java.time.LocalDateTime
import java.util.Locale
import kotlinx.coroutines.flow.first

class ExtractNoteTasks(
    private val settings: SettingsRepository,
    private val tasks: TaskRepository,
    private val ai: AiProvider?,
    private val clock: Clock,
    /** For the people of the note's space, whom the cloud can assign tasks to. */
    private val spaces: SpaceRepository? = null,
) {
    private val dateMention = Regex("\\b(?:${TaskParse.DW})\\b", RegexOption.IGNORE_CASE)

    /** Where [invoke] would send a note now: null for the rules (asked for, or the mode), which never leave the phone. */
    suspend fun engineFor(rules: Boolean = false): AiEngine? {
        val preferences = settings.observeSettings().first()
        return if (rules || preferences.extractionMode == ExtractionMode.Rules) null else preferences.aiEngine(AiStep.TaskExtraction)
    }

    suspend operator fun invoke(note: Note, places: List<String>, rules: Boolean = false): NoteExtraction {
        val preferences = settings.observeSettings().first()
        val now = LocalDateTime.now(clock)
        val existing = tasks.observeTasks().first()
        if (note.isTemplate) return NoteExtraction.Ready(emptyList())
        if (rules || preferences.extractionMode == ExtractionMode.Rules) {
            return NoteExtraction.Ready(extractTasks(note, existing, places, preferences.dayParts, now).withTagsOf(note))
        }
        val engine = preferences.aiEngine(AiStep.TaskExtraction)
        val people = spaces?.observeSpaces()?.first()?.firstOrNull { it.id == note.space }?.people.orEmpty().map { it.name }
        val parts = preferences.dayParts
        val request = TaskExtractionRequest(
            note.title + "\n" + note.body, now, clock.zone, people, places, parts.morning, parts.afternoon, parts.evening,
        )
        val today = now.toLocalDate()
        return when (val result = ai?.extractTasks(engine, request) ?: AiExtraction.Unavailable) {
            is AiExtraction.Success -> {
                fun key(title: String) = title.trim().lowercase(Locale.ROOT)
                val linked = existing.filter { it.noteId == note.id }
                val known = linked.map { key(it.title) }.toMutableSet()
                val open = openTopLevel(linked, ::key)
                val proposals = mutableListOf<Proposed>()
                val remap = mutableMapOf<Int, Int>()
                // a task proposed again, by the index of the proposal: what goes under it goes under the existing one
                val again = mutableMapOf<Int, Task>()
                result.tasks.forEachIndexed { index, candidate ->
                    if (!known.add(key(candidate.title))) {
                        if (candidate.parent == null) open[key(candidate.title)]?.let { again[index] = it }
                    } else {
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
                        val time = candidate.time?.let { formatTime(it.toString()) }
                        val task = Task(
                            TaskId.new(), note.space, candidate.title, desc = candidate.description.orEmpty(),
                            // as when it's written: a repeat starts on its first day, a time alone means today
                            day = day ?: candidate.recurrence?.first(today) ?: time?.let { today },
                            time = time.orEmpty(), deadline = deadline,
                            deadlineTime = candidate.deadlineTime?.takeIf { deadline != null }?.let { formatTime(it.toString()) }.orEmpty(),
                            prio = candidate.priority ?: 4, tags = capTags(candidate.tags), who = candidate.assignee.orEmpty(),
                            location = candidate.location.orEmpty(), noteId = note.id, projectId = note.projectId,
                            reminders = candidate.reminders, recurrence = candidate.recurrence,
                        )
                        proposals += Proposed(task, candidate.parent?.let(remap::get), candidate.evidence, candidate.parent?.let(again::get))
                    }
                }
                NoteExtraction.Ready(proposals.withTagsOf(note))
            }
            else -> NoteExtraction.Problem(result)
        }
    }
}

/** The note's open top-level tasks by their title's [key], the first of each: those a proposal can go under. */
internal fun openTopLevel(linked: List<Task>, key: (String) -> String): Map<String, Task> = buildMap {
    linked.forEach { if (it.parentId == null && !it.done) putIfAbsent(key(it.title), it) }
}

/** A note's tasks carry its tags, after their own (three at most, as always). */
private fun List<Proposed>.withTagsOf(note: Note): List<Proposed> =
    if (note.tags.isEmpty()) this else map { it.copy(task = it.task.copy(tags = capTags(it.task.tags + note.tags))) }
