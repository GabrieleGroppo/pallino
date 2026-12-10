package com.gabriele.pallino.data.ai

/**
 * Application contract: one function per [AiStep], run by the [AiEngine] given. Runtimes, prompts, HTTP and raw
 * model output stay in the implementations.
 */
interface AiProvider {
    suspend fun extractTasks(engine: AiEngine, request: TaskExtractionRequest): AiExtraction

    /**
     * The text of the photo at [photo] (a content uri the user picked), as Markdown. An engine that doesn't read photos
     * (the language models on the phone) says [PhotoReading.Unavailable].
     */
    suspend fun readPhoto(engine: AiEngine, photo: String): PhotoReading = PhotoReading.Unavailable

    /**
     * A task as written on Add, tidied: its title as an action, with the day, time, deadline, priority and place the
     * engine reads in it, given what the rules read ([TaskPrettifyRequest.rules]). An engine that can't says
     * [AiPrettify.Unavailable].
     */
    suspend fun prettifyTask(engine: AiEngine, request: TaskPrettifyRequest): AiPrettify = AiPrettify.Unavailable
}
