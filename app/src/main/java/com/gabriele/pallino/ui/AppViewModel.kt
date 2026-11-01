package com.gabriele.pallino.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.gabriele.pallino.AppContainer
import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.NoteType
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.TaskId
import com.gabriele.pallino.data.ThemeMode
import com.gabriele.pallino.data.meetings.MeetingRepository
import com.gabriele.pallino.data.notes.NoteRepository
import com.gabriele.pallino.data.settings.SettingsRepository
import com.gabriele.pallino.data.tasks.TaskRepository
import com.gabriele.pallino.data.time.TodayRepository
import com.gabriele.pallino.logic.alarms
import com.gabriele.pallino.ui.common.Messages
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDateTime

data class AppUiState(
    val isLoading: Boolean = true,
    /** Someone has said who they are; until then the welcome screen. */
    val hasUser: Boolean = false,
    val theme: ThemeMode = ThemeMode.System,
    val lowColour: Boolean = false,
    /** Add's space, where a meeting is recorded. */
    val currentSpace: SpaceId? = null,
    val meetingTasks: Boolean = true,
    val meetingMinutes: Boolean = true,
    /** A reminder or a summary is still to come: the app needs notifications. */
    val needsNotifications: Boolean = false,
)

/** The root of the app: who the user is, the theme, opening the app, and what goes from one screen to another. */
class AppViewModel(
    private val tasks: TaskRepository,
    private val notes: NoteRepository,
    private val settings: SettingsRepository,
    today: TodayRepository,
    private val meetings: MeetingRepository,
    private val messages: Messages,
    private val clock: Clock = Clock.systemDefaultZone(),
) : ViewModel() {
    val uiState: StateFlow<AppUiState> =
        combine(tasks.observeTasks(), settings.observeSettings(), settings.observeCapturePreferences(), today.observeToday()) { t, s, capture, day ->
            val now = LocalDateTime.now(clock)
            AppUiState(
                isLoading = false, hasUser = s.hasUser, theme = s.theme, lowColour = s.lowColour, currentSpace = s.currentSpace,
                meetingTasks = capture.meetingTasks, meetingMinutes = capture.meetingMinutes,
                needsNotifications = s.hasUser && alarms(t, day, s.reminderLead, s.summaryAt, s.eveningAt).any { it.at.isAfter(now) },
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppUiState())

    init {
        // Pallino Cloud, simulated: each meeting sent comes back processed after a few seconds
        viewModelScope.launch {
            meetings.observeJobs().map { jobs -> jobs.filter { !it.ready }.map { it.id } }.distinctUntilChanged().collectLatest { waiting ->
                waiting.forEach { id ->
                    delay(6_000)
                    meetings.markReady(id)
                    messages.show("Meeting processed: review it in Focus")
                }
            }
        }
    }

    /** The app comes to the screen: true when the space schedules picked a space for Add. */
    suspend fun openApp(): Boolean = settings.applyOpeningSpace() != null

    /** A reminder was tapped: its task's space is opened; false when the task is gone. */
    suspend fun openTask(id: TaskId): Boolean {
        if (tasks.observeTasks().first().none { it.id == id }) return false
        settings.applyOpeningSpace(id)
        return true
    }

    /** Going to Add: with the shared navigation on All spaces, the overviews follow Add's space. */
    fun goingToAdd() {
        viewModelScope.launch { settings.alignOverviewsOnAdd() }
    }

    /** An empty template in [space], to write at once. */
    suspend fun newTemplate(space: SpaceId): NoteId =
        notes.add(Note(NoteId.new(), space, "New template", "", type = NoteType.Template)).id

    /** A note from template [id]; null when it is gone. */
    suspend fun useTemplate(id: NoteId): NoteId? =
        notes.useTemplate(id)?.id?.also { messages.show("Note created from template") }

    suspend fun isTemplate(id: NoteId): Boolean = notes.observeNotes().first().any { it.id == id && it.isTemplate }

    companion object {
        fun factory(container: AppContainer) = viewModelFactory {
            initializer {
                AppViewModel(container.tasks, container.notes, container.settings, container.today, container.meetings, container.messages)
            }
        }
    }
}
