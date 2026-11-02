package com.gabriele.pallino.data.settings

import com.gabriele.pallino.data.ai.LocalModel
import com.gabriele.pallino.data.ai.ExtractionMode
import com.gabriele.pallino.data.NavigationPreferences
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.SpaceOpeningPreferences
import com.gabriele.pallino.data.SwipeAction
import com.gabriele.pallino.data.ThemeMode
import java.time.LocalTime

/** Every preference the user sets in Profile, and who they are. */
data class AppSettings(
    val firstName: String = "",
    val lastName: String = "",
    val theme: ThemeMode = ThemeMode.System,
    val lowColour: Boolean = false,
    val swipeRight: SwipeAction = SwipeAction.Complete,
    val swipeLeft: SwipeAction = SwipeAction.Snooze,
    /** Minutes before a task with a time it reminds of it (0 at its time), or null for none. */
    val reminderLead: Int? = 0,
    val summaryAt: LocalTime? = null,
    val eveningAt: LocalTime? = null,
    /** The language of dictation ("en", "it"), or empty for the phone's. */
    val speechLanguage: String = "",
    val keyboardBar: Boolean = true,
    val addTiles: Boolean = true,
    /** The times of "tomorrow morning", "this afternoon", "domani sera" in a task with no time written. */
    val dayParts: DayParts = DayParts(),
    val sharedNavigation: Boolean = false,
    val autoBackup: Boolean = true,
    val spaceOpening: SpaceOpeningPreferences = SpaceOpeningPreferences(),
    val navigation: NavigationPreferences = NavigationPreferences(),
    /** The space Add writes to. */
    val currentSpace: SpaceId? = null,
    /** A name typed before 0.9 (one field), offered on the welcome screen. */
    val legacyName: String? = null,
    val extractionMode: ExtractionMode = ExtractionMode.Rules,
    val localModel: LocalModel = LocalModel.Gemma4E2B,
) {
    /** The user is set up once they have a name; until then the app shows the welcome screen. */
    val hasUser: Boolean get() = firstName.isNotBlank()

    /** "GG" for Gabriele Groppo: the avatar on Add and in Profile. */
    val initials: String get() = (firstName.take(1) + lastName.take(1)).uppercase().ifEmpty { "?" }
}
