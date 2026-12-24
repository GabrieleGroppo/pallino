package me.pallino.data.settings

import me.pallino.data.ai.AiEngine
import me.pallino.data.ai.AiStep
import me.pallino.data.ai.LocalModel
import me.pallino.data.ai.AiMode
import me.pallino.data.ai.CloudAi
import me.pallino.data.SpaceId
import me.pallino.data.SwipeAction
import me.pallino.data.calendar.CalendarId
import me.pallino.data.ThemeMode
import java.time.LocalTime

/** Every preference the user sets in Profile, and who they are. */
data class AppSettings(
    val firstName: String = "",
    val lastName: String = "",
    val theme: ThemeMode = ThemeMode.System,
    /** The theme: its colours and typefaces (Material You takes the colours from the phone's wallpaper). */
    val appTheme: AppTheme = AppTheme.Default,
    /** The typeface of notes. */
    val noteFont: NoteFont = NoteFont.Default,
    val swipeLeft: SwipeAction = SwipeAction.Off,
    /** Minutes before a task with a time it reminds of it (0 at its time), or null for none. */
    val reminderLead: Int? = 0,
    val summaryAt: LocalTime? = null,
    val eveningAt: LocalTime? = null,
    /** The language of dictation ("en", "it"), or empty for the phone's. */
    val speechLanguage: String = "",
    /** The times of "tomorrow morning", "this afternoon", "domani sera" in a task with no time written. */
    val dayParts: DayParts = DayParts(),
    val autoBackup: Boolean = true,
    /** The calendars of the phone whose events Timeline shows beside the tasks; none: only the tasks. */
    val timelineCalendars: Set<CalendarId> = emptySet(),
    /**
     * Focus and Timeline show the tasks assigned to others in the spaces the user owns too; in those another account
     * shares with them, never.
     */
    val othersTasks: Boolean = false,
    /** The space a task goes to when nothing says which. */
    val currentSpace: SpaceId? = null,
    /** A name typed before 0.9 (one field), offered on the welcome screen. */
    val legacyName: String? = null,
    /** AI off, on the phone ([localModel]) or in the cloud with the user's key: one choice for every step. */
    val aiMode: AiMode = AiMode.Off,
    val localModel: LocalModel = LocalModel.Gemma4E2B,
    /** The service AI in the cloud runs on, with the user's key for it. */
    val cloudAi: CloudAi = CloudAi.Google,
) {
    /**
     * Where [step] runs: on the phone with the model picked, or on the service picked in the cloud, as [aiMode] says; null with AI off. The text
     * of a photo is read on the phone then, which needs no language model.
     */
    fun aiEngine(step: AiStep): AiEngine? = when (aiMode) {
        AiMode.Off -> if (step == AiStep.PhotoText) AiEngine.OnDevice(localModel) else null
        AiMode.OnDevice -> AiEngine.OnDevice(localModel)
        AiMode.Cloud -> AiEngine.Cloud(cloudAi)
    }

    /** The user is set up once they have a name; until then the app shows the welcome screen. */
    val hasUser: Boolean get() = firstName.isNotBlank()

    /** "GG" for Gabriele Groppo: the avatar on the tasks and in Profile. */
    val initials: String get() = (firstName.take(1) + lastName.take(1)).uppercase().ifEmpty { "?" }
}
