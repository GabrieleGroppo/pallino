package com.gabriele.pallino.data.ai

import kotlinx.coroutines.flow.StateFlow

/** Downloads carry no note text. Download cancellation removes the incomplete file. */
interface LocalModelRepository {
    val states: StateFlow<Map<LocalModel, ModelState>>
    suspend fun refresh()
    suspend fun download(model: LocalModel)
    suspend fun remove(model: LocalModel)
}
