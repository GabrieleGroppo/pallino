package com.gabriele.pallino.data.ai

import java.time.LocalDate
import java.time.ZoneId

/**
 * [AiProvider] that hands each step to the engine asked for: [onDevice] for [AiEngine.OnDevice], [cloud] for
 * [AiEngine.Cloud]. A failure is returned as it is: a step never moves from one engine to the other by itself, so a
 * note goes to the cloud only when the user delegated that step.
 */
class RoutingAiProvider(private val onDevice: AiProvider?, private val cloud: AiProvider?) : AiProvider {
    override suspend fun extractTasks(engine: AiEngine, text: String, today: LocalDate, zone: ZoneId): AiExtraction =
        engineFor(engine)?.extractTasks(engine, text, today, zone) ?: AiExtraction.Unavailable

    private fun engineFor(engine: AiEngine) = when (engine) {
        is AiEngine.OnDevice -> onDevice
        AiEngine.Cloud -> cloud
    }
}
