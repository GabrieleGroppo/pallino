package com.gabriele.pallino.data.ai

/**
 * Application contract: one function per [AiStep], run by the [AiEngine] given. Runtimes, prompts, HTTP and raw
 * model output stay in the implementations.
 */
interface AiProvider {
    suspend fun extractTasks(engine: AiEngine, request: TaskExtractionRequest): AiExtraction
}
