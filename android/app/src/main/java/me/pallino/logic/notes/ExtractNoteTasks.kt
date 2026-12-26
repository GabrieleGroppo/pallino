package me.pallino.logic.notes

import me.pallino.data.Note
import me.pallino.data.Task
import me.pallino.data.capTags
import me.pallino.data.ai.AiEngine
import me.pallino.data.ai.AiExtraction
import me.pallino.data.ai.AiProvider
import me.pallino.data.ai.AiStep
import me.pallino.data.ai.TaskExtractionRequest
import me.pallino.data.settings.SettingsRepository
import me.pallino.data.spaces.SpaceRepository
import me.pallino.data.tasks.Proposed
import me.pallino.data.tasks.TaskRepository
import me.pallino.logic.extractTasks
import me.pallino.logic.tasks.found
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
    /** Where [invoke] would send a note now: null for the rules (asked for, or AI off), which never leave the phone. */
    suspend fun engineFor(rules: Boolean = false): AiEngine? {
        val preferences = settings.getSettings()
        return if (rules) null else preferences.aiEngine(AiStep.TaskExtraction)
    }

    suspend operator fun invoke(note: Note, rules: Boolean = false): NoteExtraction {
        val preferences = settings.getSettings()
        val now = LocalDateTime.now(clock)
        val existing = tasks.getTasks()
        if (note.isTemplate) return NoteExtraction.Ready(emptyList())
        val engine = if (rules) null else preferences.aiEngine(AiStep.TaskExtraction)
        if (engine == null) {
            return NoteExtraction.Ready(extractTasks(note, existing, preferences.dayParts, now).withTagsOf(note))
        }
        val text = textForAi(note)
        if (text.isBlank()) return NoteExtraction.Ready(emptyList())
        val people = spaces?.observeSpaces()?.first()?.firstOrNull { it.id == note.space }?.people.orEmpty().map { it.name }
        val parts = preferences.dayParts
        val request = TaskExtractionRequest(text, now, clock.zone, people, parts.morning, parts.afternoon, parts.evening)
        return when (val result = ai?.extractTasks(engine, request) ?: AiExtraction.Unavailable) {
            is AiExtraction.Success -> {
                fun key(title: String) = title.trim().lowercase(Locale.ROOT)
                val linked = LinkedTasks(note, existing, ::key)
                val seen = mutableSetOf<String>()
                val proposals = mutableListOf<Proposed>()
                val remap = mutableMapOf<Int, Int>()
                // an action the note already has a task for, by its index: what goes under it goes under that task
                val again = mutableMapOf<Int, Task>()
                result.tasks.forEachIndexed { index, candidate ->
                    val match = linked.match(candidate.title, candidate.evidence)
                    if (match == null && !seen.add(key(candidate.title))) return@forEachIndexed
                    val found = candidate.found(note.space, now, preferences.dayParts)
                    val task = found.task.copy(noteId = note.id, projectId = note.projectId)
                    if (match != null) {
                        if (candidate.parent == null && linked.canHaveSubtasks(match)) again[index] = match
                        linked.refreshed(match, task, found.saidDay, candidate.evidence)?.let { proposals += Proposed(it, evidence = candidate.evidence, replaces = match) }
                    } else {
                        remap[index] = proposals.size
                        proposals += Proposed(task, candidate.parent?.let(remap::get), candidate.evidence, candidate.parent?.let(again::get))
                    }
                }
                NoteExtraction.Ready(proposals.withTagsOf(note))
            }
            else -> NoteExtraction.Problem(result)
        }
    }
}

/** What the user wrote in [note], for the AI: its title and text. */
internal fun textForAi(note: Note): String = withoutImages(note.title + "\n" + note.body)

/** A note's new tasks carry its tags, after their own (three at most, as always); a task changed keeps its own. */
private fun List<Proposed>.withTagsOf(note: Note): List<Proposed> =
    if (note.tags.isEmpty()) this else map { if (it.replaces != null) it else it.copy(task = it.task.copy(tags = capTags(it.task.tags + note.tags))) }
