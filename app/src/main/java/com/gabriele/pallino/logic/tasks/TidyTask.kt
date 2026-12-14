package com.gabriele.pallino.logic.tasks

import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.ai.AiEngine
import com.gabriele.pallino.data.ai.AiKeyRepository
import com.gabriele.pallino.data.ai.AiTidy
import com.gabriele.pallino.data.ai.AiProvider
import com.gabriele.pallino.data.ai.AiStep
import com.gabriele.pallino.data.ai.LocalModelRepository
import com.gabriele.pallino.data.ai.TidySpace
import com.gabriele.pallino.data.ai.TaskTidyRequest
import com.gabriele.pallino.data.projects.ProjectRepository
import com.gabriele.pallino.data.sameProjectName
import com.gabriele.pallino.data.sameSpaceName
import com.gabriele.pallino.data.settings.SettingsRepository
import com.gabriele.pallino.data.spaces.SpaceRepository
import java.time.Clock
import java.time.LocalDateTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onStart

/** What tidying a task came to: the two readings to choose from, or why there is no AI one. */
sealed interface TidyResult {
    data class Done(val tidied: Tidied) : TidyResult
    data class Problem(val reason: AiTidy) : TidyResult
}

/**
 * Tidies a task written on Add with AI ([AiStep.TaskTidy]), on the phone or in the cloud as the user chose: the
 * engine gets what was written, what the rules read in it and the user's spaces (their prompts and projects), and gives
 * its own reading back, with the space and project the task belongs in. Nothing is saved here: [Tidied.applyTo]
 * says what the task becomes.
 */
class TidyTask(
    private val settings: SettingsRepository,
    private val ai: AiProvider?,
    private val clock: Clock,
    private val models: LocalModelRepository? = null,
    private val key: AiKeyRepository? = null,
    /** The spaces and projects the AI may put a task in; none where it isn't told (it keeps the task where it is). */
    private val spaces: SpaceRepository? = null,
    private val projects: ProjectRepository? = null,
) {
    /**
     * Whether a task can be tidied now: on the phone, with the model picked downloaded; in the cloud, with a key saved;
     * never with AI off.
     * The models on the phone are looked at first, as nobody may have opened Profile yet.
     */
    fun observeReady(): Flow<Boolean> {
        if (ai == null) return flowOf(false)
        val states = models?.states?.onStart { models.refresh() } ?: flowOf(emptyMap())
        return combine(settings.observeSettings(), states, key?.observeKey() ?: flowOf(null)) { s, installed, saved ->
            when (val engine = s.aiEngine(AiStep.TaskTidy)) {
                AiEngine.Cloud -> saved != null
                is AiEngine.OnDevice -> installed[engine.model]?.let { it.totalBytes > 0 && it.installedBytes == it.totalBytes } == true
                null -> false
            }
        }.distinctUntilChanged()
    }

    /** Now, as the AI is told it: the day its dates are read from. */
    fun now(): LocalDateTime = LocalDateTime.now(clock)

    /** Where [invoke] would send a task now: null with AI off. */
    suspend fun engine(): AiEngine? = settings.getSettings().aiEngine(AiStep.TaskTidy)

    /**
     * [written] tidied, given [rules]: the task the rules of Add read in it (as [com.gabriele.pallino.logic.TaskParse]
     * gives it, or as saved). [places] are the known ones, which the AI may name; [projectToken], the project written
     * with "&" that isn't made yet.
     */
    suspend operator fun invoke(written: String, rules: Task, places: List<String> = emptyList(), projectToken: String? = null): TidyResult {
        val provider = ai ?: return TidyResult.Problem(AiTidy.Unavailable)
        if (written.isBlank()) return TidyResult.Problem(AiTidy.InvalidResponse)
        val preferences = settings.getSettings()
        val engine = preferences.aiEngine(AiStep.TaskTidy) ?: return TidyResult.Problem(AiTidy.Unavailable)
        val now = now()
        val today = now.toLocalDate()
        val allSpaces = spaces?.getSpaces().orEmpty()
        val allProjects = projects?.getProjects().orEmpty()
        val reading = Tidied.readingOf(rules).copy(
            space = allSpaces.firstOrNull { it.id == rules.space }?.name,
            project = projectToken ?: allProjects.firstOrNull { it.id == rules.projectId }?.name,
        )
        val known = allSpaces.map { s -> TidySpace(s.name, s.prompt, allProjects.filter { it.space == s.id }.map { it.name }) }
        val parts = preferences.dayParts
        val request = TaskTidyRequest(written, reading, now, clock.zone, places, parts.morning, parts.afternoon, parts.evening, known)
        return when (val result = provider.tidyTask(engine, request)) {
            is AiTidy.Success -> {
                val answer = result.reading
                // as when it's written: a repeat starts on its first day, which the rules know; a time alone is today
                val day = answer.day ?: rules.day.takeIf { rules.recurrence != null } ?: today.takeIf { answer.time != null }
                // the names it gave, as the space and project they are
                val space = allSpaces.firstOrNull { s -> answer.space?.let { sameSpaceName(s.name, it) } == true }
                val project = space?.let { s -> allProjects.firstOrNull { it.space == s.id && answer.project?.let { n -> sameProjectName(it.name, n) } == true } }
                TidyResult.Done(Tidied(written, reading, answer.copy(day = day), space?.id, project?.id))
            }
            else -> TidyResult.Problem(result)
        }
    }

    /** Whether tasks are tidied as they are saved, and the AI can do it now. */
    suspend fun onSave(): Boolean = settings.getSettings().tidyOnSave && observeReady().first()

    /** Whether the AI's reading wins where it differs from the rules' (Profile). */
    suspend fun aiWins(): Boolean = settings.getSettings().tidyAiWins
}
