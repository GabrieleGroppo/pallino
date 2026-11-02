package com.gabriele.pallino.data.ai

import java.time.LocalDate
import java.time.ZoneId

/**
 * Application contract: one function per [AiStep], run by the [AiEngine] given. Runtimes, prompts, HTTP and raw
 * model output stay in the implementations.
 */
interface AiProvider {
    suspend fun extractTasks(engine: AiEngine, text: String, today: LocalDate, zone: ZoneId): AiExtraction
}
