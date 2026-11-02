package com.gabriele.pallino.data.ai

sealed interface AiExtraction {
    data class Success(val tasks: List<AiTask>) : AiExtraction
    data object ModelMissing : AiExtraction
    data object Unavailable : AiExtraction
    data class InputTooLong(val maxUtf8Bytes: Int) : AiExtraction
    data object InvalidResponse : AiExtraction
    data object Failed : AiExtraction

    /** The step runs in the cloud and no Google AI Studio key is saved. */
    data object KeyMissing : AiExtraction

    /** Google refused the saved key (wrong, revoked or restricted). */
    data object KeyRejected : AiExtraction

    /** The key's quota is used up for now. */
    data object RateLimited : AiExtraction

    /** Google AI Studio couldn't be reached. */
    data object Offline : AiExtraction
}
