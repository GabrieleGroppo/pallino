package com.gabriele.pallino.logic.notes

import com.gabriele.pallino.data.ai.AiExtraction
import com.gabriele.pallino.data.tasks.Proposed

sealed interface NoteExtraction {
    data class Ready(val proposals: List<Proposed>) : NoteExtraction
    data class Problem(val reason: AiExtraction) : NoteExtraction
}
