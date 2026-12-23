package me.pallino.data.settings

import me.pallino.data.NavigationPreferences
import me.pallino.data.SpaceId
import me.pallino.data.TaskId
import me.pallino.data.SwipeAction
import me.pallino.logic.NoteFilters
import me.pallino.logic.TaskFilters
import kotlinx.coroutines.flow.Flow

/** What Search remembers: the last searches, and the order of the navigation bar it draws. */
data class SearchPreferences(
    val recentSearches: List<String> = emptyList(),
    val navigation: NavigationPreferences = NavigationPreferences(),
)

/**
 * How Notes and its archive were left: the space shown ([space], null for all), which is every overview's, and the
 * filters. [currentSpace] is Add's.
 */
data class NotesPreferences(
    val space: SpaceId? = null,
    val filters: NoteFilters = NoteFilters(),
    val currentSpace: SpaceId? = null,
    val navigation: NavigationPreferences = NavigationPreferences(),
    /** The filters the user kept, to apply with a tap. */
    val savedFilters: SavedNoteFilters = SavedNoteFilters(),
    /** Labs: the dots of the spaces at the right edge. */
    val spaceDots: Boolean = false,
    /** Cards in two columns, or one note per row. */
    val layout: NotesLayout = NotesLayout.Default,
)

/**
 * How Tasks was left (the space shown, null for all, which is every overview's, and the filters), and what the task
 * lists need: the swipe's action, the reminder every task with a time gets ([reminderLead] minutes before, null for none) and the user's
 * initials for the tasks assigned to them.
 */
data class TasksPreferences(
    val space: SpaceId? = null,
    val filters: TaskFilters = TaskFilters(),
    val swipeLeft: SwipeAction = SwipeAction.Off,
    val reminderLead: Int? = 0,
    val initials: String = "",
    val navigation: NavigationPreferences = NavigationPreferences(),
    /** Labs: the dots of the spaces at the right edge, on Tasks, Focus and Timeline. */
    val spaceDots: Boolean = false,
    /** The eye on Timeline shows all spaces, keeping the shared selection for the other tabs. */
    val timelineShowAll: Boolean = false,
    /** What the list of every task is divided by. */
    val grouping: TaskGrouping = TaskGrouping.Default,
    /** The filters the user kept for it, to apply with a tap. */
    val savedFilters: SavedTaskFilters = SavedTaskFilters(),
)

/** What Add needs: the space being written to ([currentSpace]), the quick toggles shown, the language of dictation and who the user is. */
data class CapturePreferences(
    val currentSpace: SpaceId? = null,
    val keyboardBar: Boolean = true,
    /** Add comes up with the keyboard, ready to write a task. */
    val keyboardOnAdd: Boolean = true,
    val addTiles: Boolean = true,
    /** The quick toggles for what is typed (date, priority, #tag…), next to Project. */
    val shortcutTiles: Boolean = true,
    /** The order of the quick toggles: the first ones make the row always there. */
    val quickToggles: QuickToggleOrder = QuickToggleOrder(),
    /** The times of "tomorrow morning", "domani sera": what a task written on Add gets. */
    val dayParts: DayParts = DayParts(),
    val speechLanguage: String = "",
    val firstName: String = "",
)

/** The user's preferences. Grows with the screens that move to it. */
interface SettingsRepository {
    fun observeSearchPreferences(): Flow<SearchPreferences>

    /** Puts [query] first among the recent searches (the last three, no repeats); a blank one is ignored. */
    suspend fun recordSearch(query: String)

    fun observeNotesPreferences(): Flow<NotesPreferences>

    /**
     * Shows [space] in every overview (null: all of them). A project or a tag chosen in the filters belongs to the space
     * it was picked in, so it goes back to any. A pick [fromTimeline] also turns its eye off.
     */
    suspend fun showSpace(space: SpaceId?, fromTimeline: Boolean = false)

    suspend fun setNoteFilters(filters: NoteFilters)

    /** Notes, its archive and the templates as cards in two columns or one note per row. */
    suspend fun setNotesLayout(layout: NotesLayout)

    /** Applies [change] to the filters kept for Notes as they are now. */
    suspend fun updateSavedNoteFilters(change: (SavedNoteFilters) -> SavedNoteFilters)

    fun observeTasksPreferences(): Flow<TasksPreferences>

    suspend fun setTaskFilters(filters: TaskFilters)

    /** Applies [change] to the filters kept for the tasks as they are now. */
    suspend fun updateSavedTaskFilters(change: (SavedTaskFilters) -> SavedTaskFilters)

    /** Divides the list of every task by [grouping], now and from here on. */
    suspend fun setTaskGrouping(grouping: TaskGrouping)

    suspend fun setTimelineShowAll(enabled: Boolean)

    /**
     * The side menu's choice: [space] in every overview (null: all), and in it only the tasks and notes of [project]
     * (an id, `NO_PROJECT` for those in none, or null for all). A pick [fromTimeline] also turns its eye off.
     */
    suspend fun showInOverviews(space: SpaceId?, project: String?, fromTimeline: Boolean = false)

    fun observeCapturePreferences(): Flow<CapturePreferences>

    /** The space Add writes to, shown in every overview too. */
    suspend fun setCurrentSpace(space: SpaceId)

    fun observeSettings(): Flow<AppSettings>

    /** The preferences as they are now, once: for an operation, not for a screen. */
    suspend fun getSettings(): AppSettings

    /** A notification's [task] was tapped: Add and every overview go to its space. Returns it, or null without the task. */
    suspend fun openSpaceOf(task: TaskId): SpaceId?

    /**
     * Changes the preferences [change] changes; the rest stay as they are. Times of reminders and summaries set the
     * alarms again.
     */
    suspend fun updateSettings(change: (AppSettings) -> AppSettings)
}
