package me.pallino.data.ai

/**
 * Whether Pallino uses AI, for every [AiStep] alike: [Off] (tasks are read by the rules of what the user writes, and
 * photos on the phone) or [Cloud], on the [CloudAi] picked and with the user's key.
 */
enum class AiMode {
    Off, Cloud;

    companion object {
        /**
         * The choice saved as [value]; one this version doesn't have ("OnDevice", the models on the phone until 0.31) is
         * [Off], never the cloud: only the user sends a text out. Without one, as earlier versions left their settings:
         * any step sent to the cloud ([cloudSteps], names joined by commas) is the cloud, else off.
         */
        fun read(value: String?, cloudSteps: String?): AiMode = when {
            value != null -> entries.firstOrNull { it.name == value } ?: Off
            cloudSteps.orEmpty().split(',').any { name -> AiStep.entries.any { it.name == name } } -> Cloud
            else -> Off
        }
    }
}
