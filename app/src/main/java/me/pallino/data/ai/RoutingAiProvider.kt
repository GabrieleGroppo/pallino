package me.pallino.data.ai

/**
 * [AiProvider] that hands each step to the engine asked for: [onDevice] for [AiEngine.OnDevice], the one
 * of its service in [cloud] for [AiEngine.Cloud]; photos on the phone to [photosOnDevice], which isn't a language model. A failure is returned as it
 * is: a step never moves from one engine to the other by itself, nor from
 * a service to another, so a note or a photo goes to the cloud only when the user delegated that step. A task written on Add is tidied the same way: on the phone, or in the cloud when delegated.
 */
class RoutingAiProvider(
    private val onDevice: AiProvider?,
    private val cloud: Map<CloudAi, AiProvider>,
    private val photosOnDevice: AiProvider? = onDevice,
) : AiProvider {
    override suspend fun extractTasks(engine: AiEngine, request: TaskExtractionRequest): AiExtraction =
        engineFor(engine)?.extractTasks(engine, request) ?: AiExtraction.Unavailable

    override suspend fun tidyTask(engine: AiEngine, request: TaskTidyRequest): AiTidy =
        engineFor(engine)?.tidyTask(engine, request) ?: AiTidy.Unavailable

    override suspend fun readPhoto(engine: AiEngine, photo: String): PhotoReading =
        (if (engine is AiEngine.OnDevice) photosOnDevice else engineFor(engine))?.readPhoto(engine, photo) ?: PhotoReading.Unavailable

    override suspend fun tidyNote(engine: AiEngine, text: String): NoteTidy =
        engineFor(engine)?.tidyNote(engine, text) ?: NoteTidy.Unavailable

    private fun engineFor(engine: AiEngine) = when (engine) {
        is AiEngine.OnDevice -> onDevice
        is AiEngine.Cloud -> cloud[engine.service]
    }
}
