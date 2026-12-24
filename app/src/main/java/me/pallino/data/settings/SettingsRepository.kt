package me.pallino.data.settings

import me.pallino.data.SpaceId
import me.pallino.data.TaskId
import me.pallino.data.SwipeAction
import kotlinx.coroutines.flow.Flow

/**
 * What the lists of tasks need: the swipe's action, the reminder every task with a time gets ([reminderLead] minutes
 * before, null for none) and the user's initials for the tasks assigned to them.
 */
data class TasksPreferences(
    val swipeLeft: SwipeAction = SwipeAction.Off,
    val reminderLead: Int? = 0,
    val initials: String = "",
    /** What the list of every task is divided by. */
    val grouping: TaskGrouping = TaskGrouping.Default,
    /** The filters the user kept for it, to apply with a tap. */
    val savedFilters: SavedTaskFilters = SavedTaskFilters(),
)

/** What writing a task needs: the space it goes to when nothing says which ([currentSpace]), the language of dictation and who the user is. */
data class CapturePreferences(
    val currentSpace: SpaceId? = null,
    /** The times of "tomorrow morning", "domani sera". */
    val dayParts: DayParts = DayParts(),
    val speechLanguage: String = "",
    val firstName: String = "",
)

/** The user's preferences. Grows with the screens that move to it. */
interface SettingsRepository {
    /** The filters the user kept for the notes, to apply with a tap. */
    fun observeSavedNoteFilters(): Flow<SavedNoteFilters>

    /** Applies [change] to the filters kept for Notes as they are now. */
    suspend fun updateSavedNoteFilters(change: (SavedNoteFilters) -> SavedNoteFilters)

    fun observeTasksPreferences(): Flow<TasksPreferences>

    /** Applies [change] to the filters kept for the tasks as they are now. */
    suspend fun updateSavedTaskFilters(change: (SavedTaskFilters) -> SavedTaskFilters)

    /** Divides the list of every task by [grouping], now and from here on. */
    suspend fun setTaskGrouping(grouping: TaskGrouping)

    fun observeCapturePreferences(): Flow<CapturePreferences>

    fun observeSettings(): Flow<AppSettings>

    /** The preferences as they are now, once: for an operation, not for a screen. */
    suspend fun getSettings(): AppSettings

    /** A notification's [task] was tapped: its space becomes the usual one for new tasks. Returns it, or null without the task. */
    suspend fun openSpaceOf(task: TaskId): SpaceId?

    /**
     * Changes the preferences [change] changes; the rest stay as they are. Times of reminders and summaries set the
     * alarms again.
     */
    suspend fun updateSettings(change: (AppSettings) -> AppSettings)
}
