package me.pallino.ui.timeline

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import me.pallino.AppContainer
import me.pallino.data.NavigationPreferences
import me.pallino.data.Project
import me.pallino.data.ProjectId
import me.pallino.data.Space
import me.pallino.data.SpaceId
import me.pallino.data.Task
import me.pallino.data.TaskId
import me.pallino.data.calendar.CalendarEvent
import me.pallino.data.calendar.CalendarId
import me.pallino.data.calendar.CalendarRepository
import me.pallino.data.projects.ProjectRepository
import me.pallino.data.settings.SettingsRepository
import me.pallino.data.spaces.SpaceRepository
import me.pallino.data.tasks.TaskRepository
import me.pallino.data.time.TodayRepository
import me.pallino.logic.NO_PROJECT
import me.pallino.logic.tasks.ObserveOthersTasks
import me.pallino.logic.tasks.OthersTasks
import me.pallino.logic.tasks.descendantsOf
import me.pallino.logic.timeline.DayPlan
import me.pallino.logic.mondayOf
import me.pallino.logic.timeline.openByDay
import me.pallino.logic.timeline.planDay
import me.pallino.ui.common.Celebrations
import me.pallino.ui.common.Messages
import kotlinx.coroutines.CancellationException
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

data class TimelineUiState(
    val isLoading: Boolean = true,
    val today: LocalDate = LocalDate.now(),
    /** The time it is, to the minute: where Now goes, and which task is going on. */
    val now: LocalDateTime = today.atStartOfDay(),
    /** The space, project or Inbox shown on the line. */
    val space: Space? = null,
    val project: Project? = null,
    val inbox: Boolean = false,
    /** The eye is on and there is a menu selection to return to. */
    val showingAll: Boolean = false,
    /** The day shown and its plan, for the current selection. */
    val plan: DayPlan = DayPlan(today),
    /** The open tasks in the selection, for the dots of the week and of the month. */
    val open: Map<LocalDate, Int> = emptyMap(),
    val spaces: Map<SpaceId, Space> = emptyMap(),
    val projectNames: Map<ProjectId, String> = emptyMap(),
    /** The key of each project's icon ([me.pallino.data.Project.icon]), as [projectNames] its name. */
    val projectIcons: Map<ProjectId, String> = emptyMap(),
    /** The title of each task's parent, for a subtask on its own in the plan. */
    val parentTitles: Map<TaskId, String> = emptyMap(),
    /** The names of the phone's calendars whose events are in the plan. */
    val calendarNames: Map<CalendarId, String> = emptyMap(),
    val navigation: NavigationPreferences = NavigationPreferences(),
    /** Labs: the dots of the spaces at the right edge. */
    val spaceDots: Boolean = false,
)

/** The open tasks of [day] in the selection: a dot under it when there are some. */
fun TimelineUiState.openOn(day: LocalDate): Int = open[day] ?: 0

sealed interface TimelineAction {
    /** A space picked on the dots (Labs), shown in every overview. */
    data class SpacePicked(val space: SpaceId) : TimelineAction
    /** Look at every space on Timeline alone, or return to the menu selection. */
    data class ShowAll(val enabled: Boolean) : TimelineAction
    /** What is chosen in the tasks beside, where Timeline is a page of theirs: a space, some projects, or neither. */
    data class Narrowed(val space: SpaceId?, val projects: Set<ProjectId>?) : TimelineAction
    /** Shows [day]'s plan, gone by or to come (today's again with today). */
    data class DayPicked(val day: LocalDate) : TimelineAction
    /** Ticks a task, with Undo; or unticks it. */
    data class Toggled(val id: TaskId) : TimelineAction
    /** Timeline is seen again: access to the calendars may have changed meanwhile. */
    data object Resumed : TimelineAction
}

/**
 * Timeline: what there is to do on a day, across all spaces (or in the folders' selection), from the top of the day down,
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
    /**
     * Shows the space and project of the folders chosen in Tasks and Notes, or every space with the eye. As the app
     * makes it, it shows what is chosen in the tasks beside ([TimelineAction.Narrowed]), with no eye and no dots.
     */
    private val inFolders: Boolean = false,
) : ViewModel() {
    /** The day picked, and the day it was picked on: a new day starts on today. None follows today. */
    private val picked = MutableStateFlow<Picked?>(null)

    private data class Picked(val day: LocalDate, val on: LocalDate)

    private val narrowed = MutableStateFlow(TimelineAction.Narrowed(null, null))

    private val base = combine(tasks.observeTasks(), spaces.observeSpaces(), projects.observeProjects(), today.observeToday(), today.observeNow(), ::Base)

    private data class Base(val tasks: List<Task>, val spaces: List<Space>, val projects: List<Project>, val today: LocalDate, val now: LocalDateTime)

    /** The events of the calendars chosen, over the week of the day shown, and the names of those calendars. */
    private data class Calendars(val events: List<CalendarEvent> = emptyList(), val names: Map<CalendarId, String> = emptyMap())

    @OptIn(ExperimentalCoroutinesApi::class)
    private val shownCalendars: Flow<Calendars> =
        combine(
            // a week at a time: picking another day of it asks for nothing new
            combine(picked, today.observeToday()) { p, t -> mondayOf(shownDay(p, t)) }.distinctUntilChanged(),
            settings.observeSettings().map { it.timelineCalendars }.distinctUntilChanged(),
            ::Pair,
        )
            .flatMapLatest { (monday, chosen) ->
                if (calendars == null || chosen.isEmpty()) flowOf(Calendars())
                else combine(calendars.observeEvents(chosen, monday, monday.plusDays(6)), calendars.observeCalendars()) { e, c ->
                    Calendars(e, c.filter { it.id in chosen }.associate { it.id to it.name })
                }
            }

    val uiState: StateFlow<TimelineUiState> = combine(
        base, combine(picked, narrowed, ::Pair), settings.observeTasksPreferences(), shownCalendars, othersTasks?.invoke() ?: flowOf(OthersTasks()),
    ) { b, (day, beside), prefs, cal, others ->
        val now = b.now
        val shown = shownDay(day, b.today)
        val byId = b.tasks.associateBy { it.id }
        val selected = b.spaces.firstOrNull { it.id == if (inFolders) prefs.space else beside.space }
        val space = selected.takeUnless { inFolders && prefs.timelineShowAll }
        val project = b.projects.firstOrNull { if (inFolders) it.space == space?.id && it.id.value == prefs.filters.project else beside.projects?.contains(it.id) == true }
        val inbox = inFolders && space != null && prefs.filters.project == NO_PROJECT
        val filter = if (!inFolders) null else if (inbox) NO_PROJECT else project?.id?.value
        val among = beside.projects.takeUnless { inFolders }
        // someone else's time is theirs: neither in the plan nor taking time on the line
        val mine = b.tasks.filterNot(others::hides)
        val plan = planDay(mine, shown, now, space?.id, cal.events, filter, among)
        TimelineUiState(
            isLoading = false, today = b.today, now = now, space = space, plan = plan,
            project = project, inbox = inbox, showingAll = inFolders && prefs.timelineShowAll && selected != null,
            open = openByDay(mine, now, space?.id, filter, among),
            spaces = b.spaces.associateBy { it.id }, projectNames = b.projects.associate { it.id to it.name },
            projectIcons = b.projects.associate { it.id to it.icon },
            parentTitles = plan.tasks.mapNotNull { t -> t.parentId?.let(byId::get)?.let { t.id to it.title } }.toMap(),
            calendarNames = cal.names,
            navigation = prefs.navigation, spaceDots = prefs.spaceDots && inFolders,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TimelineUiState())

    fun onAction(action: TimelineAction) {
        when (action) {
            is TimelineAction.SpacePicked -> viewModelScope.launch { settings.showSpace(action.space, fromTimeline = true) }
            is TimelineAction.ShowAll -> viewModelScope.launch {
                try {
                    settings.setTimelineShowAll(action.enabled)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    messages.show("Couldn’t save the Timeline view")
                }
            }
            is TimelineAction.Narrowed -> narrowed.value = action
            is TimelineAction.DayPicked -> {
                val today = uiState.value.today
                picked.value = action.day.takeIf { it != today }?.let { Picked(it, today) }
            }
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

    /** The day [p] picked, on the day it was picked; else today. */
    private fun shownDay(p: Picked?, today: LocalDate): LocalDate = p?.takeIf { it.on == today }?.day ?: today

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
