package com.gabriele.pallino.data.ai.local

import android.content.Context
import com.gabriele.pallino.data.ai.AiEngine
import com.gabriele.pallino.data.ai.AiExtraction
import com.gabriele.pallino.data.ai.AiProvider
import com.gabriele.pallino.data.ai.TaskExtractionRequest

/** No Google library in the foss variant: photos are read only in the cloud, with the user's key. */
@Suppress("UNUSED_PARAMETER")
class MlKitAiProvider(context: Context) : AiProvider {
    override suspend fun extractTasks(engine: AiEngine, request: TaskExtractionRequest): AiExtraction = AiExtraction.Unavailable
}
