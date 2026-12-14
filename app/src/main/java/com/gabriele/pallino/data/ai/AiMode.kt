package com.gabriele.pallino.data.ai

/**
 * Whether Pallino uses AI, and where, for every [AiStep] alike: [Off] (tasks are read by the rules of what the user
 * writes), [OnDevice] with the model picked, or [Cloud] with the user's Google AI Studio key.
 */
enum class AiMode {
    Off, OnDevice, Cloud;

    companion object {
        /**
         * The choice saved as [value]. Without one, as earlier versions left their settings: any step sent to the cloud
         * ([cloudSteps], names joined by commas) is the cloud, AI extraction ([extractionMode] "Ai", or "LocalAi" of the
         * first builds) or tidying every task saved ([tidyOnSave]) is the phone, else off.
         */
        fun read(value: String?, extractionMode: String?, cloudSteps: String?, tidyOnSave: Boolean): AiMode {
            entries.firstOrNull { it.name == value }?.let { return it }
            val steps = cloudSteps.orEmpty().split(',').filter { name -> AiStep.entries.any { it.name == name } }
            return when {
                steps.isNotEmpty() -> Cloud
                extractionMode == "Ai" || extractionMode == "LocalAi" || tidyOnSave -> OnDevice
                else -> Off
            }
        }
    }
}
