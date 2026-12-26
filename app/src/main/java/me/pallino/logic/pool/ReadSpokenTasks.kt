package me.pallino.logic.pool

import me.pallino.data.Project
import me.pallino.data.Space
import me.pallino.data.SpaceId
import me.pallino.data.ai.AiEngine
import me.pallino.data.ai.AiExtraction
import me.pallino.data.ai.AiProvider
import me.pallino.data.ai.AiSpace
import me.pallino.data.ai.AiStep
import me.pallino.data.ai.TaskExtractionRequest
import me.pallino.data.settings.SettingsRepository
import me.pallino.logic.fromSpeech
import me.pallino.logic.spokenTasks
import me.pallino.logic.tasks.found
import java.time.Clock
import java.time.LocalDateTime

/**
 * The tasks in what was dictated in one breath ("domani chiamo Luca, e il capitolo entro venerdì"). The AI chosen in
 * Profile reads it, and understands which space each one is for; with it off, or when it can't, the rules do, so that what
 * was said is never lost.
 */
class ReadSpokenTasks(private val settings: SettingsRepository, private val ai: AiProvider?, private val clock: Clock) {
    /** Where [invoke] would send what was said now: null for the rules, which never leave the phone. */
    suspend fun engineFor(): AiEngine? = settings.getSettings().aiEngine(AiStep.TaskExtraction)

    /** [spaces] are the ones it can go to, [here] the one looked at; [rules]: read here, whatever was chosen. */
    suspend operator fun invoke(said: String, spaces: List<Space>, projects: List<Project>, here: SpaceId? = null, rules: Boolean = false): SpokenTasks {
        val now = LocalDateTime.now(clock)
        val parts = settings.getSettings().dayParts
        fun line(text: String) = PoolLine(fromSpeech(text, projects.map { it.name }, now).replace(" &", " #"), now, parts)
        fun byRules() = spokenTasks(said).map { it to line(it) }.filter { (_, l) -> l.title.isNotEmpty() }.map { (words, l) -> SpokenTask(l.task(NOWHERE), l.name, said = words) }
        val engine = if (rules) null else engineFor()
        if (engine == null || said.isBlank()) return SpokenTasks(byRules())
        val places = spaces.map { s -> AiSpace(s.name, s.people.map { it.name }, projects.filter { it.space == s.id }.map { it.name }, here = s.id == here) }
        val request = TaskExtractionRequest(said, now, clock.zone, morning = parts.morning, afternoon = parts.afternoon, evening = parts.evening, spaces = places)
        val result = ai?.extractTasks(engine, request) ?: AiExtraction.Unavailable
        if (result !is AiExtraction.Success) return SpokenTasks(byRules(), problem = result)
        val tasks = mutableListOf<SpokenTask>()
        // said twice, it is one
        val at = result.tasks.map { t ->
            tasks.indexOfFirst { it.task.title.equals(t.title, ignoreCase = true) }.takeIf { it >= 0 } ?: tasks.size.also {
                tasks += SpokenTask(t.found(NOWHERE, now, parts).task.copy(source = ""), t.project, space = t.space?.let { spaces[it].id }, said = t.evidence)
            }
        }
        result.tasks.forEachIndexed { i, t ->
            val over = t.parent?.let(at::get) ?: return@forEachIndexed
            if (over < at[i] && tasks[over].parent == null && tasks.none { it.parent == at[i] }) tasks[at[i]] = tasks[at[i]].copy(parent = over)
        }
        return SpokenTasks(tasks, byAi = true)
    }

    private companion object {
        /** Where it goes is decided after it is read. */
        val NOWHERE = SpaceId("")
    }
}
