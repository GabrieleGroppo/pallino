package com.gabriele.pallino.ui.ai

import com.gabriele.pallino.data.ai.AiStep

/** The switch that delegates [this] step to the cloud, in Profile → AI. */
fun AiStep.cloudSwitchTitle() = when (this) {
    AiStep.TaskExtraction -> "Task extraction in the cloud"
}

fun AiStep.cloudSwitchDescription() = when (this) {
    AiStep.TaskExtraction -> "Extract sends the note's title and text to Google AI Studio with your key, instead of using the model on this phone."
}

/** The cloud model (GeminiApi.MODEL in data/ai/remote), as Profile names it. */
const val CLOUD_MODEL_NAME = "Gemini 3.5 Flash-Lite"
