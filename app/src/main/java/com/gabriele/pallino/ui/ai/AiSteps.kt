package com.gabriele.pallino.ui.ai

import com.gabriele.pallino.data.ai.AiStep

/** The switch that delegates [this] step to the cloud, in Profile → AI. */
fun AiStep.cloudSwitchTitle() = when (this) {
    AiStep.TaskExtraction -> "Task extraction in the cloud"
    AiStep.PhotoText -> "Text of photos in the cloud"
    AiStep.TaskPrettify -> "Prettify in the cloud"
}

fun AiStep.cloudSwitchDescription() = when (this) {
    AiStep.TaskExtraction -> "Extract sends the note's title and text to Google AI Studio with your key, instead of using the model on this phone."
    AiStep.PhotoText -> "A photo read into a note goes to Google AI Studio with your key: better with handwriting, lists and tables. Off, it is read on this phone."
    AiStep.TaskPrettify -> "A task tidied on Add goes to Google AI Studio with your key, as written, with the names, prompts and projects of your spaces: faster and more careful than the model on this phone."
}

/** The cloud model (GeminiApi.MODEL in data/ai/remote), as Profile names it. */
const val CLOUD_MODEL_NAME = "Gemini 3.5 Flash-Lite"
