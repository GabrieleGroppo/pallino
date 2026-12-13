package com.gabriele.pallino.data.ai

/** What tidying a task came to. */
sealed interface AiTidy {
    /** The task as the engine reads it, already checked against what was written. */
    data class Success(val reading: TaskReading) : AiTidy
    data object ModelMissing : AiTidy
    data object Unavailable : AiTidy
    data class InputTooLong(val maxUtf8Bytes: Int) : AiTidy
    data object InvalidResponse : AiTidy
    data object Failed : AiTidy

    /** The step runs in the cloud and no Google AI Studio key is saved. */
    data object KeyMissing : AiTidy

    /** Google refused the saved key (wrong, revoked or restricted). */
    data object KeyRejected : AiTidy

    /** The key's quota is used up for now. */
    data object RateLimited : AiTidy

    /** Google AI Studio couldn't be reached. */
    data object Offline : AiTidy
}
