package me.pallino.data.ai

/** A service that runs AI in the cloud with the user's own key ([AiEngine.Cloud]). Its name is how it is saved. */
enum class CloudAi {
    /** Gemini, on Google AI Studio. */
    Google,

    /** Mistral AI, on its own API. */
    Mistral;

    companion object {
        /** The one saved as [value]; Google without one, the only service of earlier versions. */
        fun read(value: String?): CloudAi = entries.firstOrNull { it.name == value } ?: Google
    }
}
