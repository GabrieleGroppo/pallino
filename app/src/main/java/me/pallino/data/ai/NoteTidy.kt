package me.pallino.data.ai

/** What laying out a note's Markdown ([AiStep.NoteTidy]) came to. */
sealed interface NoteTidy {
    /** The note's text laid out again. */
    data class Success(val markdown: String) : NoteTidy

    /** The step doesn't run where the user chose AI: on the phone, or AI is off. */
    data object Unavailable : NoteTidy
    data class InputTooLong(val maxUtf8Bytes: Int) : NoteTidy

    /** No whole note came back, or not the words of this one. */
    data object InvalidResponse : NoteTidy
    data object Failed : NoteTidy

    /** No key is saved for the service picked. */
    data object KeyMissing : NoteTidy

    /** The service refused the saved key (wrong, revoked or restricted). */
    data object KeyRejected : NoteTidy

    /** The key is good, but its account has no plan or credit the service takes requests with. */
    data object NoCredit : NoteTidy

    /** The key's quota is used up for now. */
    data object RateLimited : NoteTidy

    /** The service couldn't be reached. */
    data object Offline : NoteTidy
}
