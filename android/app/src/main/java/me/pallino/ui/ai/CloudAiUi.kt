package me.pallino.ui.ai

import androidx.annotation.DrawableRes
import me.pallino.R
import me.pallino.data.ai.CloudAi

/** A service of AI in the cloud, as Profile and its key's dialog show it. */
class CloudAiUi(
    val name: String,
    /** The model that runs there (MODEL of its API in data/ai/remote). */
    val model: String,
    /** What its key is called. */
    val keyName: String,
    /** Where a key is made. */
    val keysPage: String,
    @param:DrawableRes val logo: Int,
    /** What to know before making a key there. */
    val note: String? = null,
)

private val Google = CloudAiUi("Google", "Gemini 3.5 Flash-Lite", "Google AI Studio key", "https://aistudio.google.com/apikey", R.drawable.logo_google)
private val Mistral = CloudAiUi(
    "Mistral", "Mistral Small 4", "Mistral API key", "https://console.mistral.ai/api-keys", R.drawable.logo_mistral,
    note = "Mistral's free plan doesn't include its API: the account needs a paid plan or prepaid credit.",
)

val CloudAi.ui: CloudAiUi
    get() = when (this) {
        CloudAi.Google -> Google
        CloudAi.Mistral -> Mistral
    }
