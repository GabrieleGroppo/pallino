package com.gabriele.pallino.data.settings

import com.gabriele.pallino.data.NavigationPreferences
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.TaskId
import com.gabriele.pallino.data.SwipeAction
import com.gabriele.pallino.logic.NoteFilters
import com.gabriele.pallino.logic.TaskFilters
import kotlinx.coroutines.flow.Flow

/** What Search remembers: the last searches, and the order of the navigation bar it draws. */
data class SearchPreferences(
    val recentSearches: List<String> = emptyList(),
    val navigation: NavigationPreferences = NavigationPreferences(),
)

/**
 * How Notes and its archive were left: the space shown ([space], null for all) and the filters. With one space on every tab
 * (Same space on every tab, or the Labs' shared navigation) the space is the one of every overview; [sharedNavigation]
 * says whether the Labs' dots are shown. [currentSpace] is Add's.
 */
data class NotesPreferences(
    val space: SpaceId? = null,
    val filters: NoteFilters = NoteFilters(),
    val sharedNavigation: Boolean = false,
    val currentSpace: SpaceId? = null,
    val navigation: NavigationPreferences = NavigationPreferences(),
    /** The filters the user kept, to apply with a tap. */
    val savedFilters: SavedNoteFilters = SavedNoteFilters(),
)

/**
 * How Tasks was left (the space shown, null for all, and the filters), and what the task lists need: the swipe
 * actions, the reminder every task with a time gets ([reminderLead] minutes before, null for none) and the user's
 * initials for the tasks assigned to them.
 */
data class TasksPreferences(
    val space: SpaceId? = null,
    val filters: TaskFilters = TaskFilters(),
    val sharedNavigation: Boolean = false,
    /** The Labs' side menu picks the space of every tab, Focus's too. */
    val sideMenu: Boolean = false,
    val swipeRight: SwipeAction = SwipeAction.Complete,
    val swipeLeft: SwipeAction = SwipeAction.Snooze,
    val reminderLead: Int? = 0,
    val initials: String = "",
    val navigation: NavigationPreferences = NavigationPreferences(),
)

/** What Add needs: the space being written to ([currentSpace]), the quick toggles shown, the language of dictation and who the user is. */
data class CapturePreferences(
    val currentSpace: SpaceId? = null,
    val sharedNavigation: Boolean = false,
    val keyboardBar: Boolean = true,
    val addTiles: Boolean = true,
    /** The quick toggles for what is typed (date, priority, #tag…), next to Project. */
    val shortcutTiles: Boolean = true,
    /** The order of the quick toggles: the first ones make the row always there. */
    val quickToggles: QuickToggleOrder = QuickToggleOrder(),
    /** The times of "tomorrow morning", "domani sera": what a task written on Add gets. */
    val dayParts: DayParts = DayParts(),
    val speechLanguage: String = "",
    val firstName: String = "",
    val initials: String = "",
    val navigation: NavigationPreferences = NavigationPreferences(),
)

/** The user's preferences. Grows with the screens that move to it. */
interface SettingsRepository {
    fun observeSearchPreferences(): Flow<SearchPreferences>

    /** Puts [query] first among the recent searches (the last three, no repeats); a blank one is ignored. */
    suspend fun recordSearch(query: String)

    fun observeNotesPreferences(): Flow<NotesPreferences>

    /**
     * Shows [space] in Notes (null: all of them), or in every overview when the tabs share one space. A project or a tag
     * chosen in the filters belongs to the space it was picked in, so it goes back to any.
     */
    suspend fun showNotesOf(space: SpaceId?)

    suspend fun setNoteFilters(filters: NoteFilters)

    /** Applies [change] to the filters kept for Notes as they are now. */
    suspend fun updateSavedNoteFilters(change: (SavedNoteFilters) -> SavedNoteFilters)

    fun observeTasksPreferences(): Flow<TasksPreferences>

    /** Shows [space] in Tasks (null: all), or in every overview when the tabs share one space; filters as for notes. */
    suspend fun showTasksOf(space: SpaceId?)

    suspend fun setTaskFilters(filters: TaskFilters)

    /**
     * The side menu's choice: [space] in every overview (null: all), and in it only the tasks and notes of [project]
     * (an id, `NO_PROJECT` for those in none, or null for all).
     */
    suspend fun showInOverviews(space: SpaceId?, project: String?)

    fun observeCapturePreferences(): Flow<CapturePreferences>

    /** The space Add writes to (when the tabs share one space, every overview's). */
    suspend fun setCurrentSpace(space: SpaceId)

    fun observeSettings(): Flow<AppSettings>

    /** The preferences as they are now, once: for an operation, not for a screen. */
    suspend fun getSettings(): AppSettings

    /**
     * The app is opened: Add (and, with the shared navigation, every overview) goes to the space a notification's
     * [task] is in, or to the one the space schedules pick now. Returns that space, or null when none applies.
     */
    suspend fun applyOpeningSpace(task: TaskId? = null): SpaceId?

    /** Going to Add on All spaces when the tabs share one space: the overviews take Add's space, as Add has one. */
    suspend fun alignOverviewsOnAdd()

    /**
     * Changes the preferences [change] changes; the rest stay as they are. Turning on one space on every tab (or the shared space navigation)
     * aligns every overview on Add's space; times of reminders and summaries set the alarms again.
     */
    suspend fun updateSettings(change: (AppSettings) -> AppSettings)
}
