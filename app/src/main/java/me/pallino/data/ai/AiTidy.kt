package me.pallino.data.ai

/** What tidying a task came to. */
sealed interface AiTidy {
    /** The task as the engine reads it, already checked against what was written. */
    data class Success(val reading: TaskReading) : AiTidy
    data object ModelMissing : AiTidy
    data object Unavailable : AiTidy
    data class InputTooLong(val maxUtf8Bytes: Int) : AiTidy
    data object InvalidResponse : AiTidy
    data object Failed : AiTidy

    /** The step runs in the cloud and no key for its service is saved. */
    data object KeyMissing : AiTidy

    /** The service refused the saved key (wrong, revoked or restricted). */
    data object KeyRejected : AiTidy

    /** The key is good, but its account has no plan or credit the service takes requests with. */
    data object NoCredit : AiTidy

    /** The key's quota is used up for now. */
    data object RateLimited : AiTidy

    /** The service couldn't be reached. */
    data object Offline : AiTidy
}
