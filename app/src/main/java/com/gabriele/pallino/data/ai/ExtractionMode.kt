package com.gabriele.pallino.data.ai

/** How Extract finds tasks: the rules of what the user writes, or AI (on the phone or in the cloud, per [AiStep]). */
enum class ExtractionMode {
    Rules, Ai;

    companion object {
        /** A saved value; "LocalAi" is what the first builds with AI saved. */
        fun read(value: String?): ExtractionMode = if (value == "LocalAi") Ai else entries.firstOrNull { it.name == value } ?: Rules
    }
}
