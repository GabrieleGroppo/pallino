package com.gabriele.pallino.data.ai

/**
 * A step of AI processing. All of them run where Profile's AI choice says ([AiMode]): on the phone, or with their own
 * Google AI Studio key. A new AI function adds its step here and its function to [AiProvider].
 */
enum class AiStep {
    TaskExtraction,

    /** The text of a photo, into a note: on the phone with ML Kit (Play builds), or with Gemini. */
    PhotoText,

    /**
     * A task written on Add, tidied: its title as an action ("devo ritirare il pane" is "Ritira il pane"), and what the
     * rules read in it checked against what was written.
     */
    TaskTidy,
}
