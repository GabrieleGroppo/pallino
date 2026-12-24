package me.pallino.data.ai

/** Where one step of AI processing runs. */
sealed interface AiEngine {
    /** On the phone: only the text of a photo ([AiStep.PhotoText]), which takes no language model. */
    data object OnDevice : AiEngine

    /** On [service], with the user's own key: the note's text leaves the phone. */
    data class Cloud(val service: CloudAi) : AiEngine
}
