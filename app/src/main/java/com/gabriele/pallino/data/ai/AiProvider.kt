package com.gabriele.pallino.data.ai

import java.time.LocalDate
import java.time.ZoneId

/** Application contract: runtime, prompts and raw model output stay in the implementation. */
interface AiProvider {
    suspend fun extract(model: LocalModel, text: String, today: LocalDate, zone: ZoneId): AiExtraction
}
