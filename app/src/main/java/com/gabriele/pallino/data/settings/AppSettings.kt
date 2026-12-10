package com.gabriele.pallino.data.settings

import com.gabriele.pallino.data.ai.AiEngine
import com.gabriele.pallino.data.ai.AiStep
import com.gabriele.pallino.data.ai.LocalModel
import com.gabriele.pallino.data.ai.ExtractionMode
import com.gabriele.pallino.data.NavigationPreferences
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.SpaceOpeningPreferences
import com.gabriele.pallino.data.SwipeAction
import com.gabriele.pallino.data.calendar.CalendarId
import com.gabriele.pallino.data.ThemeMode
import java.time.LocalTime

/** Every preference the user sets in Profile, and who they are. */
data class AppSettings(
    val firstName: String = "",
    val lastName: String = "",
    val theme: ThemeMode = ThemeMode.System,
    /** How much of the spaces' colours the app shows. */
    val colour: ColourMode = ColourMode.Default,
    /** Standard, or small: the top of the screens takes less room. */
    val size: UiSize = UiSize.Standard,
    /** Material You: the lists, sheets and menus take their colours from the phone's wallpaper (Android 12 and later). */
    val materialYou: Boolean = false,
    /** The typeface of notes. */
    val noteFont: NoteFont = NoteFont.Default,
    val swipeLeft: SwipeAction = SwipeAction.Snooze,
    /** Minutes before a task with a time it reminds of it (0 at its time), or null for none. */
    val reminderLead: Int? = 0,
    val summaryAt: LocalTime? = null,
    val eveningAt: LocalTime? = null,
    /** The language of dictation ("en", "it"), or empty for the phone's. */
    val speechLanguage: String = "",
    val keyboardBar: Boolean = true,
    /** Add comes up with the keyboard, ready to write a task (from the + and from the New task shortcut and widget). */
    val keyboardOnAdd: Boolean = true,
    val addTiles: Boolean = true,
    /** The quick toggles for what is typed (date, priority, #tag…) next to Project on Add. */
    val shortcutTiles: Boolean = true,
    /** Which quick toggles come first on Add (the row always there), and the order of the others. */
    val quickToggles: QuickToggleOrder = QuickToggleOrder(),
    /** The times of "tomorrow morning", "this afternoon", "domani sera" in a task with no time written. */
    val dayParts: DayParts = DayParts(),
    /** How long a pomodoro's focus and its break last (Focus → the tomato). */
    val pomodoro: PomodoroLengths = PomodoroLengths(),
    val autoBackup: Boolean = true,
    /** The calendars of the phone whose events Timeline shows beside the tasks; none: only the tasks. */
    val timelineCalendars: Set<CalendarId> = emptySet(),
    /**
     * Focus and Timeline show the tasks assigned to others in the spaces the user owns too; in those another account
     * shares with them, never.
     */
    val othersTasks: Boolean = false,
    /** Labs: the dots of the spaces on Tasks, Notes, Focus and Timeline too, as on Add. */
    val spaceDots: Boolean = false,
    val spaceOpening: SpaceOpeningPreferences = SpaceOpeningPreferences(),
    val navigation: NavigationPreferences = NavigationPreferences(),
    /** A pull down at the top of a page opens Search; off, Search is only its button at the top. */
    val pullToSearch: Boolean = true,
    /** The space Add writes to. */
    val currentSpace: SpaceId? = null,
    /** A name typed before 0.9 (one field), offered on the welcome screen. */
    val legacyName: String? = null,
    val extractionMode: ExtractionMode = ExtractionMode.Rules,
    val localModel: LocalModel = LocalModel.Gemma4E2B,
    /** The AI steps the user delegates to Google AI Studio with their key; the others run on the phone. */
    val cloudAiSteps: Set<AiStep> = emptySet(),
    /** Every task written on Add is tidied by AI once it is saved ([AiStep.TaskPrettify]), not only with Prettify. */
    val prettifyOnSave: Boolean = false,
    /**
     * When the AI reads a task's day, time, deadline, priority or place unlike the rules of Add, its reading is the one
     * kept; off, the task stays as the rules read it, and its title as written.
     */
    val prettifyAiWins: Boolean = false,
) {
    /** Where [step] runs: in the cloud if the user delegated it, else on the phone with the model picked. */
    fun aiEngine(step: AiStep): AiEngine = if (step in cloudAiSteps) AiEngine.Cloud else AiEngine.OnDevice(localModel)

    /** The user is set up once they have a name; until then the app shows the welcome screen. */
    val hasUser: Boolean get() = firstName.isNotBlank()

    /** "GG" for Gabriele Groppo: the avatar on Add and in Profile. */
    val initials: String get() = (firstName.take(1) + lastName.take(1)).uppercase().ifEmpty { "?" }
}
