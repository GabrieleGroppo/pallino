package me.pallino.data.ai

/** A space as the AI is told of it, to say which one a task is for: what it is called, who else is in it and its projects. */
data class AiSpace(
    val name: String,
    val people: List<String> = emptyList(),
    val projects: List<String> = emptyList(),
    /** The one the user is looking at: where a task goes when nothing says otherwise. */
    val here: Boolean = false,
)
