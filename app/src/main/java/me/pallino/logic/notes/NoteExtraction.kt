package me.pallino.logic.notes

import me.pallino.data.ai.AiExtraction
import me.pallino.data.tasks.Proposed

sealed interface NoteExtraction {
    data class Ready(val proposals: List<Proposed>) : NoteExtraction
    data class Problem(val reason: AiExtraction) : NoteExtraction
}
