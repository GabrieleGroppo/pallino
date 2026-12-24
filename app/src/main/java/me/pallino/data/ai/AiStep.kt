package me.pallino.data.ai

/**
 * A step of AI processing. All of them run where Profile's AI choice says ([AiMode]): with the user's own key on
 * the [CloudAi] picked, or without AI. A new AI function adds its step here and its function to [AiProvider].
 */
enum class AiStep {
    TaskExtraction,

    /** The text of a photo, into a note: on the phone with ML Kit (Play builds), or in the cloud. */
    PhotoText,
}
