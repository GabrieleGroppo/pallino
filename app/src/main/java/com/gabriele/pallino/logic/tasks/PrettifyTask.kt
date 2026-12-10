package com.gabriele.pallino.logic.tasks

import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.ai.AiEngine
import com.gabriele.pallino.data.ai.AiKeyRepository
import com.gabriele.pallino.data.ai.AiPrettify
import com.gabriele.pallino.data.ai.AiProvider
import com.gabriele.pallino.data.ai.AiStep
import com.gabriele.pallino.data.ai.LocalModelRepository
import com.gabriele.pallino.data.ai.TaskPrettifyRequest
import com.gabriele.pallino.data.settings.SettingsRepository
import java.time.Clock
import java.time.LocalDateTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onStart

/** What tidying a task came to: the two readings to choose from, or why there is no AI one. */
sealed interface PrettifyResult {
    data class Done(val prettified: Prettified) : PrettifyResult
    data class Problem(val reason: AiPrettify) : PrettifyResult
}

/**
 * Tidies a task written on Add with AI ([AiStep.TaskPrettify]), on the phone or in the cloud as the user chose: the
 * engine gets what was written and what the rules read in it, and gives its own reading back. Nothing is saved here:
 * [Prettified.applyTo] says what the task becomes.
 */
class PrettifyTask(
    private val settings: SettingsRepository,
    private val ai: AiProvider?,
    private val clock: Clock,
    private val models: LocalModelRepository? = null,
    private val key: AiKeyRepository? = null,
) {
    /**
     * Whether a task can be tidied now: on the phone, with the model picked downloaded; in the cloud, with a key saved.
     * The models on the phone are looked at first, as nobody may have opened Profile yet.
     */
    fun observeReady(): Flow<Boolean> {
        if (ai == null) return flowOf(false)
        val states = models?.states?.onStart { models.refresh() } ?: flowOf(emptyMap())
        return combine(settings.observeSettings(), states, key?.observeKey() ?: flowOf(null)) { s, installed, saved ->
            when (val engine = s.aiEngine(AiStep.TaskPrettify)) {
                AiEngine.Cloud -> saved != null
                is AiEngine.OnDevice -> installed[engine.model]?.let { it.totalBytes > 0 && it.installedBytes == it.totalBytes } == true
            }
        }.distinctUntilChanged()
    }

    /** Where [invoke] would send a task now. */
    suspend fun engine(): AiEngine = settings.getSettings().aiEngine(AiStep.TaskPrettify)

    /**
     * [written] tidied, given [rules]: the task the rules of Add read in it (as [com.gabriele.pallino.logic.TaskParse]
     * gives it, or as saved). [places] are the known ones, which the AI may name.
     */
    suspend operator fun invoke(written: String, rules: Task, places: List<String> = emptyList()): PrettifyResult {
        val provider = ai ?: return PrettifyResult.Problem(AiPrettify.Unavailable)
        if (written.isBlank()) return PrettifyResult.Problem(AiPrettify.InvalidResponse)
        val preferences = settings.getSettings()
        val now = LocalDateTime.now(clock)
        val today = now.toLocalDate()
        val reading = Prettified.readingOf(rules)
        val parts = preferences.dayParts
        val request = TaskPrettifyRequest(written, reading, now, clock.zone, places, parts.morning, parts.afternoon, parts.evening)
        return when (val result = provider.prettifyTask(preferences.aiEngine(AiStep.TaskPrettify), request)) {
            is AiPrettify.Success -> {
                val answer = result.reading
                // as when it's written: a repeat starts on its first day, which the rules know; a time alone is today
                val day = answer.day ?: rules.day.takeIf { rules.recurrence != null } ?: today.takeIf { answer.time != null }
                PrettifyResult.Done(Prettified(written, reading, answer.copy(day = day)))
            }
            else -> PrettifyResult.Problem(result)
        }
    }

    /** Whether tasks are tidied as they are saved, and the AI can do it now. */
    suspend fun onSave(): Boolean = settings.getSettings().prettifyOnSave && observeReady().first()

    /** Whether the AI's reading wins where it differs from the rules' (Profile). */
    suspend fun aiWins(): Boolean = settings.getSettings().prettifyAiWins
}
