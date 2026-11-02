package com.gabriele.pallino.data.ai

/** What happened to a key the user typed: Google is asked first, and only a key it accepts is saved. */
sealed interface SaveAiKeyResult {
    data object Saved : SaveAiKeyResult
    data object Blank : SaveAiKeyResult
    data object Rejected : SaveAiKeyResult
    data object Offline : SaveAiKeyResult
    data class Failed(val status: Int) : SaveAiKeyResult
}
