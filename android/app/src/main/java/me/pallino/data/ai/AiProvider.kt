package me.pallino.data.ai

/**
 * Application contract: one function per [AiStep], run by the [AiEngine] given. Runtimes, prompts, HTTP and raw
 * model output stay in the implementations.
 */
interface AiProvider {
    /** The tasks in a note. An engine that doesn't look for them (the reader of photos on the phone) says [AiExtraction.Unavailable]. */
    suspend fun extractTasks(engine: AiEngine, request: TaskExtractionRequest): AiExtraction

    /**
     * The text of the photo at [photo] (a content uri the user picked), as Markdown. An engine that doesn't read photos
     * says [PhotoReading.Unavailable].
     */
    suspend fun readPhoto(engine: AiEngine, photo: String): PhotoReading = PhotoReading.Unavailable
}
