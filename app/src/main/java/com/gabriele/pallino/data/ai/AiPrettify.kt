package com.gabriele.pallino.data.ai

/** What tidying a task came to. */
sealed interface AiPrettify {
    /** The task as the engine reads it, already checked against what was written. */
    data class Success(val reading: TaskReading) : AiPrettify
    data object ModelMissing : AiPrettify
    data object Unavailable : AiPrettify
    data class InputTooLong(val maxUtf8Bytes: Int) : AiPrettify
    data object InvalidResponse : AiPrettify
    data object Failed : AiPrettify

    /** The step runs in the cloud and no Google AI Studio key is saved. */
    data object KeyMissing : AiPrettify

    /** Google refused the saved key (wrong, revoked or restricted). */
    data object KeyRejected : AiPrettify

    /** The key's quota is used up for now. */
    data object RateLimited : AiPrettify

    /** Google AI Studio couldn't be reached. */
    data object Offline : AiPrettify
}
