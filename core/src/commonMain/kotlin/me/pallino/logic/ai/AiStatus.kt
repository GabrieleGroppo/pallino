package me.pallino.logic.ai

/** What the HTTP status of an AI service's answer means: alike for all of them. One that can't be reached has none. */
enum class AiStatus {
    Ok,
    KeyRejected,

    /** The key is good, its account isn't paid for. */
    NoCredit,
    RateLimited,
    Failed;

    companion object {
        fun of(status: Int): AiStatus = when (status) {
            in 200..299 -> Ok
            401, 403 -> KeyRejected
            402 -> NoCredit
            429 -> RateLimited
            else -> Failed
        }
    }
}
