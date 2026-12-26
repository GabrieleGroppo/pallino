package me.pallino.data.ai

/** What reading the text of a photo ([AiStep.PhotoText]) came to. */
sealed interface PhotoReading {
    /** The text in the photo, as Markdown: lines, lists and tables kept where the engine could tell them. */
    data class Read(val text: String) : PhotoReading

    /** The photo was read, and holds no text. */
    data object NoText : PhotoReading

    /** The picture couldn't be opened (gone, not a picture, too big). */
    data object Unreadable : PhotoReading

    /** The reader on the phone is still being installed by Google Play services: in a minute it is there. */
    data object NotReady : PhotoReading

    /** Nothing reads photos where the step runs (no reader in this build, or no Google Play services). */
    data object Unavailable : PhotoReading

    /** The step runs in the cloud and no key for its service is saved. */
    data object KeyMissing : PhotoReading

    /** The service refused the saved key. */
    data object KeyRejected : PhotoReading

    /** The key is good, but its account has no plan or credit the service takes requests with. */
    data object NoCredit : PhotoReading

    /** The key's quota is used up for now. */
    data object RateLimited : PhotoReading

    /** The service couldn't be reached. */
    data object Offline : PhotoReading

    data object Failed : PhotoReading
}
