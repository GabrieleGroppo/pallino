package com.gabriele.pallino.ui.timeline

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.gabriele.pallino.AppContainer
import com.gabriele.pallino.data.NavigationPreferences
import com.gabriele.pallino.data.Project
import com.gabriele.pallino.data.ProjectId
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.TaskId
import com.gabriele.pallino.data.calendar.CalendarEvent
import com.gabriele.pallino.data.calendar.CalendarId
import com.gabriele.pallino.data.calendar.CalendarRepository
import com.gabriele.pallino.data.projects.ProjectRepository
import com.gabriele.pallino.data.settings.SettingsRepository
import com.gabriele.pallino.data.spaces.SpaceRepository
import com.gabriele.pallino.data.tasks.TaskRepository
import com.gabriele.pallino.data.time.TodayRepository
import com.gabriele.pallino.logic.tasks.ObserveOthersTasks
import com.gabriele.pallino.logic.tasks.OthersTasks
import com.gabriele.pallino.logic.tasks.descendantsOf
import com.gabriele.pallino.logic.timeline.DayPlan
import com.gabriele.pallino.logic.timeline.planDay
import com.gabriele.pallino.ui.common.Celebrations
import com.gabriele.pallino.ui.common.Messages
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime

/** How many days the strip at the top offers, today first. */
const val TIMELINE_DAYS = 7

/** A day of the strip: how many open tasks it has, in the space shown. */
data class TimelineDay(val day: LocalDate, val open: Int)

data class TimelineUiState(
    val isLoading: Boolean = true,
    val today: LocalDate = LocalDate.now(),
    /** The time it is, to the minute: where Now goes, and which task is going on. */
    val now: LocalDateTime = today.atStartOfDay(),
    /** The space every overview shows (null: all). */
    val space: Space? = null,
    /** The day shown and its plan, for [space]. */
    val plan: DayPlan = DayPlan(today),
    /** Today and the days after it, to pick one. */
    val days: List<TimelineDay> = emptyList(),
    val spaces: Map<SpaceId, Space> = emptyMap(),
    val projectNames: Map<ProjectId, String> = emptyMap(),
    /** The title of each task's parent, for a subtask on its own in the plan. */
    val parentTitles: Map<TaskId, String> = emptyMap(),
    /** The names of the phone's calendars whose events are in the plan. */
    val calendarNames: Map<CalendarId, String> = emptyMap(),
    val navigation: NavigationPreferences = NavigationPreferences(),
    /** Labs: the dots of the spaces at the right edge. */
    val spaceDots: Boolean = false,
)

sealed interface TimelineAction {
    /** A space picked on the dots (Labs), shown in every overview. */
    data class SpacePicked(val space: SpaceId) : TimelineAction
    /** Shows [day]'s plan (today's again with today). */
    data class DayPicked(val day: LocalDate) : TimelineAction
    /** Ticks a task, with Undo; or unticks it. */
    data class Toggled(val id: TaskId) : TimelineAction
    /** Timeline is seen again: access to the calendars may have changed meanwhile. */
    data object Resumed : TimelineAction
}

/**
 * Timeline: what there is to do on a day, in the space the menu shows or in all of them, from the top of the day down,
 * with the events of the phone's calendars chosen in Profile.
 */
class TimelineViewModel(
    private val tasks: TaskRepository,
    spaces: SpaceRepository,
    projects: ProjectRepository,
    private val settings: SettingsRepository,
    today: TodayRepository,
    private val messages: Messages,
    /** The phone's calendars; none in tests that don't need them. */
    private val calendars: CalendarRepository? = null,
    /** Which tasks of others are left out; without it, every one of them. */
    othersTasks: ObserveOthersTasks? = null,
    /** Confetti for a task done; none in tests that don't need it. */
    private val celebrations: Celebrations? = null,
) : ViewModel() {
    /** The day picked; null follows today, also once it becomes tomorrow. */
    private val picked = MutableStateFlow<LocalDate?>(null)

    private val base = combine(tasks.observeTasks(), spaces.observeSpaces(), projects.observeProjects(), today.observeToday(), today.observeNow(), ::Base)

    private data class Base(val tasks: List<Task>, val spaces: List<Space>, val projects: List<Project>, val today: LocalDate, val now: LocalDateTime)

    /** The events of the calendars chosen, over the days of the strip, and the names of those calendars. */
    private data class Calendars(val events: List<CalendarEvent> = emptyList(), val names: Map<CalendarId, String> = emptyMap())

    @OptIn(ExperimentalCoroutinesApi::class)
    private val shownCalendars: Flow<Calendars> =
        combine(today.observeToday(), settings.observeSettings().map { it.timelineCalendars }.distinctUntilChanged(), ::Pair)
            .flatMapLatest { (first, chosen) ->
                if (calendars == null || chosen.isEmpty()) flowOf(Calendars())
                else combine(calendars.observeEvents(chosen, first, first.plusDays(TIMELINE_DAYS - 1L)), calendars.observeCalendars()) { e, c ->
                    Calendars(e, c.filter { it.id in chosen }.associate { it.id to it.name })
                }
            }

    val uiState: StateFlow<TimelineUiState> = combine(base, picked, settings.observeTasksPreferences(), shownCalendars, othersTasks?.invoke() ?: flowOf(OthersTasks())) { b, day, prefs, cal, others ->
        val now = b.now
        val shown = day?.takeIf { !it.isBefore(b.today) } ?: b.today
        val byId = b.tasks.associateBy { it.id }
        val space = b.spaces.firstOrNull { it.id == prefs.space }
        // someone else's time is theirs: neither in the plan nor taking time on the line
        val mine = b.tasks.filterNot(others::hides)
        val plan = planDay(mine, shown, now, space?.id, cal.events)
        TimelineUiState(
            isLoading = false, today = b.today, now = now, space = space, plan = plan,
            days = (0 until TIMELINE_DAYS).map { b.today.plusDays(it.toLong()) }.map { d ->
                TimelineDay(d, if (d == shown) plan.open else planDay(mine, d, now, space?.id).open)
            },
            spaces = b.spaces.associateBy { it.id }, projectNames = b.projects.associate { it.id to it.name },
            parentTitles = plan.tasks.mapNotNull { t -> t.parentId?.let(byId::get)?.let { t.id to it.title } }.toMap(),
            calendarNames = cal.names,
            navigation = prefs.navigation, spaceDots = prefs.spaceDots,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TimelineUiState())

    fun onAction(action: TimelineAction) {
        when (action) {
            is TimelineAction.SpacePicked -> viewModelScope.launch { settings.showSpace(action.space) }
            is TimelineAction.DayPicked -> picked.value = action.day.takeIf { it != uiState.value.today }
            is TimelineAction.Toggled -> viewModelScope.launch {
                val all = tasks.getTasks()
                val t = all.firstOrNull { it.id == action.id } ?: return@launch
                // as in Focus: the task alone, and Undo puts it back with what was below it
                val before = listOf(t) + all.descendantsOf(t.id)
                tasks.toggle(t.id)
                if (!t.done) celebrations?.taskDone(t)
                if (!t.done) messages.show("“${t.title}” done", "Undo") { tasks.restore(before) }
            }
            TimelineAction.Resumed -> calendars?.refresh()
        }
    }

    companion object {
        fun factory(container: AppContainer) = viewModelFactory {
            initializer {
                TimelineViewModel(
                    container.tasks, container.spaces, container.projects, container.settings, container.today, container.messages,
                    container.calendars,
                    container.observeOthersTasks,
                    container.celebrations,
                )
            }
        }
    }
}
