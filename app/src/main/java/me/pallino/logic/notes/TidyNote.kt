package me.pallino.logic.notes

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import me.pallino.data.ai.AiProvider
import me.pallino.data.ai.AiStep
import me.pallino.data.ai.NoteTidy
import me.pallino.data.settings.SettingsRepository

/**
 * A note's Markdown put in order by AI (Tidy Markdown), asked from its page: the text goes to the service picked in
 * Profile, with the user's key, and comes back with the same words ([tidiedNote]). Nothing is saved here.
 */
class TidyNote(private val settings: SettingsRepository, private val ai: AiProvider?) {
    /** Whether AI runs where a note can be tidied: in the cloud. Without a key it is still offered, and says to add one. */
    fun observeOffered(): Flow<Boolean> =
        settings.observeSettings().map { ai != null && it.aiEngine(AiStep.NoteTidy) != null }.distinctUntilChanged()

    suspend operator fun invoke(text: String): NoteTidy {
        if (text.isBlank()) return NoteTidy.Success(text)
        val engine = settings.getSettings().aiEngine(AiStep.NoteTidy) ?: return NoteTidy.Unavailable
        return when (val tidy = ai?.tidyNote(engine, text) ?: NoteTidy.Unavailable) {
            is NoteTidy.Success -> tidiedNote(tidy.markdown, text)?.let { NoteTidy.Success(it) } ?: NoteTidy.InvalidResponse
            else -> tidy
        }
    }
}
