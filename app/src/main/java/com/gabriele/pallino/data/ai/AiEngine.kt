package com.gabriele.pallino.data.ai

/** Where one step of AI processing runs. */
sealed interface AiEngine {
    /** On the phone, with the model the user downloaded and picked. */
    data class OnDevice(val model: LocalModel) : AiEngine

    /** Google AI Studio, with the user's own key: the note's text leaves the phone. */
    data object Cloud : AiEngine
}
