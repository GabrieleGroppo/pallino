package me.pallino.data.ai

/**
 * A step of AI processing. All of them run where Profile's AI choice says ([AiMode]): on the phone ([NoteTidy] doesn't),
 * or with their own key on the [CloudAi] picked. A new AI function adds its step here and its function to [AiProvider].
 */
enum class AiStep {
    TaskExtraction,

    /** The text of a photo, into a note: on the phone with ML Kit (Play builds), or in the cloud. */
    PhotoText,

    /**
     * A task written on Add, tidied: its title as an action ("devo ritirare il pane" is "Ritira il pane"), and what the
     * rules read in it checked against what was written.
     */
    TaskTidy,

    /**
     * A note's Markdown put in order, its words the same (Tidy Markdown). Only in the cloud: a note comes back whole, too
     * long an answer for the models on the phone.
     */
    NoteTidy,
}
