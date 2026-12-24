package me.pallino.data.ai

/**
 * [AiProvider] that hands each step to the engine asked for: [onDevice], which reads photos, for [AiEngine.OnDevice], and
 * the one of its service in [cloud] for [AiEngine.Cloud]. A failure is returned as it is: a step never moves from one
 * engine to the other by itself, nor from a service to another, so a note or a photo goes to the cloud only when the user
 * chose it.
 */
class RoutingAiProvider(private val onDevice: AiProvider?, private val cloud: Map<CloudAi, AiProvider>) : AiProvider {
    override suspend fun extractTasks(engine: AiEngine, request: TaskExtractionRequest): AiExtraction =
        engineFor(engine)?.extractTasks(engine, request) ?: AiExtraction.Unavailable

    override suspend fun readPhoto(engine: AiEngine, photo: String): PhotoReading =
        engineFor(engine)?.readPhoto(engine, photo) ?: PhotoReading.Unavailable

    private fun engineFor(engine: AiEngine) = when (engine) {
        AiEngine.OnDevice -> onDevice
        is AiEngine.Cloud -> cloud[engine.service]
    }
}
