package me.pallino.logic.pool

import me.pallino.data.Note
import me.pallino.data.NoteId
import me.pallino.data.SpaceId
import me.pallino.data.ai.AiEngine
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
        val engine = extract.engineFor() ?: return SpokenTasks(byRules())
        val read = when (val result = extract(Note(NoteId("spoken"), space, "", named(said, projects)))) {
            is NoteExtraction.Problem -> return SpokenTasks(byRules(), problem = result.reason)
            is NoteExtraction.Ready -> result.proposals
        }
        return SpokenTasks(read.map { p ->
            // the phone's models give only the days: the rest is in the words they quote, unless another task has the same
            val own = p.evidence?.takeIf { e -> engine is AiEngine.OnDevice && read.count { it.evidence == e } == 1 }?.let(::line)
            val more = own?.task(space)
            val t = p.task
            SpokenTask(
                t.copy(
                    noteId = null, projectId = null, tags = emptyList(), source = "",
                    day = t.day ?: more?.day, time = t.time.ifEmpty { more?.time.orEmpty() }, prio = if (t.prio == 4) more?.prio ?: 4 else t.prio, who = t.who.ifEmpty { more?.who.orEmpty() },
                ),
                name = t.tags.firstOrNull() ?: own?.name, parent = p.parent,
            )
        }, byAi = true)
    }

    /** "nel progetto tesi" as "#tesi", for a project there is: the mark the AI knows. */
    private fun named(said: String, projects: List<String>): String = projects.sortedByDescending { it.length }.fold(said) { text, name ->
        Regex("(?<![\\p{L}\\p{N}])(?:project|progetto)\\s+${Regex.escape(name)}(?![\\p{L}\\p{N}])", RegexOption.IGNORE_CASE).replace(text) { "#" + projectSlug(name) }
    }
}
