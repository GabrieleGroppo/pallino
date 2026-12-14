package com.gabriele.pallino.ui

import com.gabriele.pallino.data.settings.AppTheme
import com.gabriele.pallino.data.NavDestination

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.gabriele.pallino.AppContainer
import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.NoteType
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.TaskId
import com.gabriele.pallino.data.ThemeMode
import com.gabriele.pallino.data.notes.NoteRepository
import com.gabriele.pallino.data.settings.NoteFont
import com.gabriele.pallino.data.settings.ColourMode
import com.gabriele.pallino.data.settings.UiSize
import com.gabriele.pallino.data.settings.SettingsRepository
import com.gabriele.pallino.data.tasks.TaskRepository
import com.gabriele.pallino.data.time.TodayRepository
import com.gabriele.pallino.logic.alarms
import com.gabriele.pallino.ui.common.Messages
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.Clock
import java.time.LocalDateTime

data class AppUiState(
    val isLoading: Boolean = true,
    /** Someone has said who they are; until then the welcome screen. */
    val hasUser: Boolean = false,
    val theme: ThemeMode = ThemeMode.System,
    val colour: ColourMode = ColourMode.Default,
    val size: UiSize = UiSize.Standard,
    val appTheme: AppTheme = AppTheme.Default,
    val noteFont: NoteFont = NoteFont.Default,
    /** A pull down at the top of a page opens Search (Profile → Navigation). */
    val pullToSearch: Boolean = true,
    /** A reminder or a summary is still to come: the app needs notifications. */
    val needsNotifications: Boolean = false,
    /** The first tab of the bar, from the left: where the app opens after it was closed, and where Back ends. */
    val firstTab: NavDestination = NavDestination.Tasks,
)

/** The root of the app: who the user is, the theme, opening the app, and what goes from one screen to another. */
class AppViewModel(
    private val tasks: TaskRepository,
    private val notes: NoteRepository,
    private val settings: SettingsRepository,
    today: TodayRepository,
    private val messages: Messages,
    private val clock: Clock = Clock.systemDefaultZone(),
) : ViewModel() {
    val navigation = AppNavigation()

    val uiState: StateFlow<AppUiState> =
        combine(tasks.observeTasks(), settings.observeSettings(), today.observeToday()) { t, s, day ->
            val now = LocalDateTime.now(clock)
            AppUiState(
                isLoading = false, hasUser = s.hasUser, theme = s.theme, colour = s.colour, size = s.size, appTheme = s.appTheme, noteFont = s.noteFont,
                pullToSearch = s.pullToSearch,
                needsNotifications = s.hasUser && alarms(t, day, s.reminderLead, s.summaryAt, s.eveningAt).any { it.at.isAfter(now) },
                firstTab = s.navigation.visible.first(),
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppUiState())

    /** Every task by id: what the tasks written in notes show. */
    val tasksById: StateFlow<Map<String, Task>> = tasks.observeTasks()
        .map { all -> all.associateBy { it.id.value } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /** Ticks or unticks a task from its block in a note (a habit moves to its next date). */
    fun toggleTask(id: TaskId) {
        viewModelScope.launch { tasks.toggle(id) }
    }

    /** The app comes to the screen: the space schedules may pick the space shown. */
    suspend fun openApp() {
        settings.applyOpeningSpace()
    }

    /** A reminder was tapped: its task's space is opened; false when the task is gone. */
    suspend fun openTask(id: TaskId): Boolean {
        if (tasks.getTask(id) == null) return false
        settings.applyOpeningSpace(id)
        return true
    }

    /** An empty template in [space], to write at once. */
    suspend fun newTemplate(space: SpaceId): NoteId =
        notes.add(Note(NoteId.new(), space, "New template", "", type = NoteType.Template)).id

    /** A note from template [id]; null when it is gone. */
    suspend fun useTemplate(id: NoteId): NoteId? =
        notes.useTemplate(id)?.id?.also { messages.show("Note created from template") }

    /** Note [id] as it is now, or null. */
    suspend fun note(id: NoteId): Note? = notes.getNote(id)

    suspend fun isTemplate(id: NoteId): Boolean = notes.getNote(id)?.isTemplate == true

    companion object {
        fun factory(container: AppContainer) = viewModelFactory {
            initializer {
                AppViewModel(container.tasks, container.notes, container.settings, container.today, container.messages)
            }
        }
    }
}
