package me.pallino.logic.pool

import me.pallino.data.Note
import me.pallino.data.NoteId
import me.pallino.data.SpaceId
import me.pallino.data.settings.DayParts
import me.pallino.logic.fromSpeech
import me.pallino.logic.notes.ExtractNoteTasks
import me.pallino.logic.notes.NoteExtraction
import me.pallino.logic.projectSlug
import me.pallino.logic.spokenTasks
import java.time.Clock
import java.time.LocalDateTime

/**
 * The tasks in what was said in one breath ("domani chiamo Luca, e il report entro venerdì"). It is read as a note is, by
 * the AI chosen in Profile; with it off, or when it can't, by the rules, so that what was said is never lost.
 */
class ReadSpokenTasks(private val extract: ExtractNoteTasks, private val clock: Clock) {
    /** [space] is the one it would go to, for its people; [projects] the names there are, to know them when they are said. */
    suspend operator fun invoke(said: String, space: SpaceId, projects: List<String>, dayParts: DayParts): SpokenTasks {
        fun line(text: String) = PoolLine(fromSpeech(text, projects, LocalDateTime.now(clock)).replace(" &", " #"), LocalDateTime.now(clock), dayParts)
        fun byRules() = spokenTasks(said).map(::line).filter { it.title.isNotEmpty() }.map { SpokenTask(it.task(space), it.name) }
        if (extract.engineFor() == null) return SpokenTasks(byRules())
        val read = when (val result = extract(Note(NoteId("spoken"), space, "", named(said, projects)))) {
            is NoteExtraction.Problem -> return SpokenTasks(byRules(), problem = result.reason)
            is NoteExtraction.Ready -> result.proposals
        }
        return SpokenTasks(read.map { p ->
            SpokenTask(p.task.copy(noteId = null, projectId = null, tags = emptyList(), source = ""), name = p.task.tags.firstOrNull(), parent = p.parent)
        }, byAi = true)
    }

    /** "nel progetto tesi" as "#tesi", for a project there is: the mark the AI knows. */
    private fun named(said: String, projects: List<String>): String = projects.sortedByDescending { it.length }.fold(said) { text, name ->
        Regex("(?<![\\p{L}\\p{N}])(?:project|progetto)\\s+${Regex.escape(name)}(?![\\p{L}\\p{N}])", RegexOption.IGNORE_CASE).replace(text) { "#" + projectSlug(name) }
    }
}
