package me.pallino.data.ai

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
     * engine reads in it, given what the rules read ([TaskTidyRequest.rules]). An engine that can't says
     * [AiTidy.Unavailable].
     */
    suspend fun tidyTask(engine: AiEngine, request: TaskTidyRequest): AiTidy = AiTidy.Unavailable

    /**
     * The Markdown of a note's [text] laid out again, not checked yet against what it says. An engine that can't (the
     * models on the phone) says [NoteTidy.Unavailable].
     */
    suspend fun tidyNote(engine: AiEngine, text: String): NoteTidy = NoteTidy.Unavailable
}
