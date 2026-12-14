package com.gabriele.pallino.data

import com.gabriele.pallino.data.settings.AppTheme
import com.gabriele.pallino.data.ai.AiStep
import com.gabriele.pallino.data.projects.MAX_PROJECTS
import com.gabriele.pallino.data.spaces.MAX_PEOPLE
import com.gabriele.pallino.data.ai.LocalModel
import com.gabriele.pallino.data.ai.AiMode
import com.gabriele.pallino.data.tasks.TaskStatus
import com.gabriele.pallino.logic.DayFilter
import com.gabriele.pallino.logic.NO_PRIORITY
import com.gabriele.pallino.logic.NoteFilters
import com.gabriele.pallino.logic.projects.ProjectIconKeys
import com.gabriele.pallino.logic.NoteKind
import com.gabriele.pallino.logic.notesTab
import com.gabriele.pallino.logic.NotePin
import com.gabriele.pallino.logic.NoteContent
import com.gabriele.pallino.logic.TaskFilters
import com.gabriele.pallino.logic.noteProjectToken
import com.gabriele.pallino.logic.withTagsWritten
import com.gabriele.pallino.logic.notes.titleFollowingText
import com.gabriele.pallino.logic.notes.hasAutoTitle
import com.gabriele.pallino.logic.bookmarks.BookmarkMarkdown
import com.gabriele.pallino.logic.writtenTags
import com.gabriele.pallino.logic.projectNameFrom
import com.gabriele.pallino.logic.stripProjects
import com.gabriele.pallino.logic.focusContextOf
import com.gabriele.pallino.logic.isYours
import com.gabriele.pallino.logic.toggleTodoLine
import com.gabriele.pallino.logic.notes.tickedTodo
import com.gabriele.pallino.logic.sinkDone
import com.gabriele.pallino.logic.timeOf
import com.gabriele.pallino.data.tasks.Proposed
import com.gabriele.pallino.logic.notes.fillTemplateDates
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import com.gabriele.pallino.data.settings.DayParts
import com.gabriele.pallino.data.settings.PomodoroLengths
import com.gabriele.pallino.data.settings.NoteFont
import com.gabriele.pallino.data.settings.ColourMode
import com.gabriele.pallino.data.settings.NotesLayout
import com.gabriele.pallino.data.settings.QuickToggleOrder
import com.gabriele.pallino.data.settings.SavedNoteFilters
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.util.Locale
import com.gabriele.pallino.data.calendar.CalendarId
import org.json.JSONArray
import org.json.JSONObject
import com.gabriele.pallino.logic.notes.writtenText
import com.gabriele.pallino.logic.notes.TASK_REF_OPEN
import com.gabriele.pallino.logic.notes.taskRefOf
import com.gabriele.pallino.logic.notes.withRefRetitled
import com.gabriele.pallino.logic.notes.withRefUnlinked
import com.gabriele.pallino.logic.notes.withTaskBlockAt

// compiled once, not at every call
private val SPACES = Regex("\\s+")


/** A space id that matches no space, to compare spaces regardless of their ids. */
private val NO_SPACE = SpaceId("")

/**
 * The app's rules over everything it keeps: tasks, notes, spaces and their people, projects, places, the trash and the
 * preferences. It is made for one change at a time: the Room repositories ([com.gabriele.pallino.data.local.RoomStore])
 * load it from the database inside a transaction (the tasks, the notes and the trash only if the operation needs them),
 * apply one operation, and every list it saves through [persistence] is written as the rows that changed; then it is
 * dropped. Nothing of it lives on between changes: the database is the only copy. Made without [persistence], it works
 * on its own lists (tests, reading a backup).
 */
class DataEditor(private val persistence: Persistence? = null, internal val clock: Clock = Clock.systemDefaultZone()) {
    /** Whether [tasks], [notes] were never saved (a new start): read with them. */
    private var tasksUnsaved = false
    private var notesUnsaved = false

    /**
     * Every task, in list order. Read the first time something needs them, as [notes] and [trash]: what reads or changes
     * only the spaces, the projects or the preferences doesn't read the tasks and the texts of the notes.
     */
    private val tasksLoad = lazy { persistence?.loadTasks()?.toMutableList() ?: mutableListOf<Task>().also { tasksUnsaved = true } }
    val tasks: MutableList<Task> by tasksLoad

    /** Whether [tasks] has been read in this editor's life, as [notesLoaded] says of the notes. */
    val tasksLoaded: Boolean get() = tasksLoad.isInitialized()

    /** Every note, whole, in list order; read the first time something needs them. */
    private val notesLoad = lazy { persistence?.loadNotes()?.toMutableList() ?: mutableListOf<Note>().also { notesUnsaved = true } }
    val notes: MutableList<Note> by notesLoad

    /**
     * Whether [notes] has been read in this editor's life: a write of notes that doesn't go through it (the sync's, a
     * row at a time) can be made only while it hasn't, or the editor would save over it what it read before.
     */
    val notesLoaded: Boolean get() = notesLoad.isInitialized()

    val projects = mutableListOf<Project>()
    /** Known locations, for "at …" in tasks. */
    val places = mutableListOf<Place>()

    /** The spaces in their order. */
    val spaces = mutableListOf<Space>().apply { addAll(defaultSpaces()) }

    /** The space with [id], if there is one. */
    fun spaceOf(id: SpaceId?): Space? = id?.let { sid -> spaces.firstOrNull { it.id == sid } }

    /** The space with [id], or the first when it is gone. */
    fun spaceFor(id: SpaceId): Space = spaceOf(id) ?: spaces.first()

    /** Where space [id] is among the spaces, or -1. */
    fun spaceIndex(id: SpaceId?): Int = spaces.indexOfFirst { it.id == id }

    private var todayState = LocalDate.now(clock)

    /**
     * Today, as the screens show it ("Today", "Overdue"). Dates are absolute, so nothing is rewritten when the day
     * changes: [refreshToday] only moves this along (when the app comes back, or an alarm wakes it up).
     */
    val today: LocalDate get() = todayState

    /** Today by the clock; also brings [today] up to date. */
    private fun currentDay(): LocalDate = LocalDate.now(clock).also(::refreshToday)

    /** Brings [today] to [now] (the clock's date by default). */
    fun refreshToday(now: LocalDate = LocalDate.now(clock)) {
        if (now != todayState) todayState = now
    }

    private var spaceState = spaces.first().id
    private var keyboardBarState = true
    private var firstNameState = ""
    private var lastNameState = ""
    private var showAddTilesState = true
    private var keyboardOnAddState = true
    private var showShortcutTilesState = true
    private var quickToggleOrderState = QuickToggleOrder()
    private var reminderLeadState: Int? = 0
    private var summaryAtState: LocalTime? = null
    private var eveningAtState: LocalTime? = null
    private var aiModeState = AiMode.Off
    private var localModelState = LocalModel.Gemma4E2B
    private var tidyOnSaveState = false
    private var tidyAiWinsState = false
    private var dayPartsState = DayParts()
    private var pomodoroState = PomodoroLengths()
    private var autoBackupState = true
    private var spaceDotsState = false
    private var pullToSearchState = true
    private var speechLanguageState = ""
    private var swipeLeftState = SwipeAction.Snooze
    private var recentSearchesState: List<String> = emptyList()
    val recentSearches: List<String> get() = recentSearchesState

    fun recordSearch(query: String) {
        val cleaned = query.trim()
        if (cleaned.isEmpty()) return
        val next = (listOf(cleaned) + recentSearchesState.filterNot { it.equals(cleaned, ignoreCase = true) }).take(3)
        if (next != recentSearchesState) {
            recentSearchesState = next
            persistence?.setSetting("recentSearches", JSONArray(next).toString())
        }
    }

    private fun readRecentSearches(value: String?): List<String> = runCatching {
        val array = JSONArray(value ?: "[]")
        (0 until array.length()).mapNotNull { array.optString(it).trim().takeIf(String::isNotEmpty) }
            .distinctBy { it.lowercase(Locale.ROOT) }.take(3)
    }.getOrDefault(emptyList())

    private var navigationState = NavigationPreferences()
    private var noteFiltersState = NoteFilters()
    private var savedNoteFiltersState = SavedNoteFilters()
    /** The filters of the tab of Notes not shown, as it was left (none yet: any). */
    private var otherNotesTabState: NoteFilters? = null
    private var overviewSpaceState: SpaceId? = null
    private var taskFiltersState = TaskFilters()

    /** The space Add writes to. Picking one shows it in every overview too. */
    var space: SpaceId
        get() = spaceState
        set(v) = selectSpaceScope(v)

    /** Add's space gone with the data it was in: the first one, the overviews as they are. */
    private fun keepAddOnASpace() {
        if (spaceOf(spaceState) != null) return
        spaceState = spaces.first().id
        persistence?.setSetting("space", spaceState.value)
    }

    /** A task's notification was tapped: Add and every overview go to its space. Returns it, or null without the task. */
    fun openSpaceOf(taskId: TaskId): SpaceId? {
        val space = task(taskId)?.space?.takeIf { spaceOf(it) != null } ?: return null
        selectSpaceScope(space)
        return space
    }

    /** Order and visibility of the primary navigation, shared by all screens and included in backups. */
    var navigation: NavigationPreferences
        get() = navigationState
        set(v) {
            navigationState = v.normalized()
            navigationState.settings().forEach { (k, value) -> persistence?.setSetting(k, value) }
        }

    /**
     * The side menu's choice: [space] in every overview (null: all of them) and, in it, only what is in [project]
     * (`NO_PROJECT`: in none of its projects; null: all), for tasks and notes alike.
     */
    fun showInOverviews(space: SpaceId?, project: String?, fromTimeline: Boolean = false) {
        selectSpaceScope(space, fromTimeline)
        val chosen = project.takeIf { overviewSpaceState != null }
        if (taskFiltersState.project != chosen) taskFilters = taskFiltersState.copy(project = chosen)
        if (noteFiltersState.project != chosen) noteFilters = noteFiltersState.copy(project = chosen)
    }

    /**
     * The space Tasks, Notes, the archive, Focus and Timeline show, or null for all of them. Kept under the name it had
     * when Tasks alone did.
     */
    var overviewSpace: SpaceId?
        get() = overviewSpaceState?.takeIf { spaceOf(it) != null }
        set(v) {
            overviewSpaceState = v?.takeIf { spaceOf(it) != null }
            persistence?.setSetting("tasksSpace", overviewSpaceState?.value.orEmpty())
        }

    /** Shows [id] in every overview (null: all of them); Add takes it too, or keeps its last one. */
    fun selectSpaceScope(id: SpaceId?, fromTimeline: Boolean = false) {
        // A choice made on Timeline itself puts the selected space or project back in view.
        if (fromTimeline && timelineShowAll) timelineShowAll = false
        val chosen = id?.takeIf { spaceOf(it) != null }
        if (chosen != overviewSpaceState) {
            taskFilters = taskFiltersState.forOtherSpace(toAll = chosen == null)
            noteFilters = noteFiltersState.forOtherSpace(toAll = chosen == null)
            otherNotesTabState?.let { otherNotesTab = it.forOtherSpace(toAll = chosen == null) }
        }
        overviewSpace = chosen
        if (chosen != null) {
            spaceState = chosen
            persistence?.setSetting("space", chosen.value)
        }
    }

    /** Keyboard toolbar variant for tasks: A = one scrollable row, B = tiles on top. */
    /** The quick toggles in the bar above the keyboard on Add. */
    var showKeyboardBar: Boolean
        get() = keyboardBarState
        set(v) {
            keyboardBarState = v
            persistence?.setSetting("keyboardBar", v.toString())
        }

    /** Add comes up with the keyboard, ready to write a task. */
    var keyboardOnAdd: Boolean
        get() = keyboardOnAddState
        set(v) {
            keyboardOnAddState = v
            persistence?.setSetting("keyboardOnAdd", v.toString())
        }

    /** The Preview and Project tiles under the text on Add. */
    var showAddTiles: Boolean
        get() = showAddTilesState
        set(v) {
            showAddTilesState = v
            persistence?.setSetting("taskTiles", v.toString())
        }

    /** The quick toggles for what is typed (date, priority, #tag…) next to Project on Add. */
    var showShortcutTiles: Boolean
        get() = showShortcutTilesState
        set(v) {
            showShortcutTilesState = v
            persistence?.setSetting("shortcutTiles", v.toString())
        }

    /** The order of the quick toggles on Add, set in Profile. */
    var quickToggleOrder: QuickToggleOrder
        get() = quickToggleOrderState
        set(v) {
            quickToggleOrderState = v.normalized()
            persistence?.setSetting("quickToggleOrder", quickToggleOrderState.encode())
        }

    var firstName: String
        get() = firstNameState
        set(v) {
            firstNameState = v
            persistence?.setSetting("user_first", v)
        }

    var lastName: String
        get() = lastNameState
        set(v) {
            lastNameState = v
            persistence?.setSetting("user_last", v)
        }

    /** The user is set up once they have a name; until then the app shows the welcome screen. */
    val hasUser: Boolean get() = firstNameState.isNotBlank()

    /** "G" for Gabriele: the avatar on Capture and in Profile. */
    val initials: String get() = (firstNameState.take(1) + lastNameState.take(1)).uppercase().ifEmpty { "?" }

    /** A name typed before 0.9 (one field), offered on the welcome screen. */
    val legacyName: String? get() = legacyNameState

    private var legacyNameState: String? = null

    /** How much of the spaces' colours the app shows: as its theme does (Fireworks, all of them). */
    val colour: ColourMode get() = appThemeState.colour


    private var notesLayoutState = NotesLayout.Default

    /** Notes as cards in two columns or one per row; the UI applies it. */
    var notesLayout: NotesLayout
        get() = notesLayoutState
        set(v) {
            notesLayoutState = v
            persistence?.setSetting("notesLayout", v.key)
        }

    private var timelineShowAllState = false

    /** The eye on Timeline shows every space independently of the other tabs. */
    var timelineShowAll: Boolean
        get() = timelineShowAllState
        set(v) {
            timelineShowAllState = v
            persistence?.setSetting("timelineShowAll", v.toString())
        }

    private var timelineCalendarsState: Set<CalendarId> = emptySet()

    /** The calendars of the phone whose events Timeline shows; none: Timeline shows only tasks. */
    var timelineCalendars: Set<CalendarId>
        get() = timelineCalendarsState
        set(v) {
            timelineCalendarsState = v
            persistence?.setSetting("timelineCalendars", encodeCalendars(v))
        }

    private fun encodeCalendars(calendars: Set<CalendarId>) = JSONArray(calendars.map { it.value }.sorted()).toString()

    private fun readCalendars(value: String?): Set<CalendarId> = runCatching {
        val array = JSONArray(value ?: "[]")
        (0 until array.length()).mapNotNull { array.optString(it).takeIf(String::isNotEmpty)?.let(::CalendarId) }.toSet()
    }.getOrDefault(emptySet())

    private var othersTasksState = false

    /** Focus and Timeline show the tasks assigned to others in the spaces the user owns too. */
    var othersTasks: Boolean
        get() = othersTasksState
        set(v) {
            othersTasksState = v
            persistence?.setSetting("othersTasks", v.toString())
        }

    private var appThemeState = AppTheme.Default

    /**
     * The theme ([AppTheme]); the UI applies it. "materialYou", and the colour ("colour", "lowColour") it shows, are
     * still written, for the versions before themes.
     */
    var appTheme: AppTheme
        get() = appThemeState
        set(v) {
            appThemeState = v
            persistence?.setSetting("appTheme", v.key)
            persistence?.setSetting("materialYou", (v == AppTheme.MaterialYou).toString())
            persistence?.setSetting("colour", v.colour.key)
            persistence?.setSetting("lowColour", (v.colour == ColourMode.Low).toString())
        }

    /**
     * The reminder every task with a day and a time gets without asking: this many minutes before it (0, the default,
     * at its time), or null for none.
     */
    var reminderLead: Int?
        get() = reminderLeadState
        set(v) {
            reminderLeadState = v
            persistence?.setSetting("reminderLead", v?.toString() ?: "off")
        }

    /** When the morning summary comes (today's tasks, the overdue ones, the deadlines), or null: off, the default. */
    var summaryAt: LocalTime?
        get() = summaryAtState
        set(v) {
            summaryAtState = v
            persistence?.setSetting("summary", v?.toString() ?: "off")
        }

    /** When the evening summary comes (what's left today, tomorrow's tasks and deadlines), or null: off, the default. */
    var eveningAt: LocalTime?
        get() = eveningAtState
        set(v) {
            eveningAtState = v
            persistence?.setSetting("evening", v?.toString() ?: "off")
        }

    /** AI off, on the phone or in the cloud, and the local model selected in Profile. */
    var aiMode: AiMode
        get() = aiModeState
        set(value) {
            aiModeState = value
            persistence?.setSetting("aiMode", value.name)
            // as earlier versions read it, for a backup restored there
            persistence?.setSetting("extractionMode", if (value == AiMode.Off) "Rules" else "Ai")
            persistence?.setSetting("aiCloudSteps", if (value == AiMode.Cloud) encodeAiSteps(AiStep.entries.toSet()) else "")
        }
    var localModel: LocalModel
        get() = localModelState
        set(value) { localModelState = value; persistence?.setSetting("localModel", value.name) }

    /** Tasks written on Add tidied by AI once saved; and whether the AI's reading wins where it differs from the rules'. */
    var tidyOnSave: Boolean
        get() = tidyOnSaveState
        set(value) { tidyOnSaveState = value; persistence?.setSetting("tidyOnSave", value.toString()) }
    var tidyAiWins: Boolean
        get() = tidyAiWinsState
        set(value) { tidyAiWinsState = value; persistence?.setSetting("tidyAiWins", value.toString()) }

    /** The times of "tomorrow morning", "this afternoon", "domani sera" in a task written with no time. */
    var dayParts: DayParts
        get() = dayPartsState
        set(v) {
            dayPartsState = v
            persistence?.setSetting("dayParts", v.encode())
        }

    /** How long a pomodoro's focus and its break last. */
    var pomodoro: PomodoroLengths
        get() = pomodoroState
        set(v) {
            pomodoroState = v
            persistence?.setSetting("pomodoro", v.encode())
        }

    /** A backup a day on the phone, the last 7 ([AutoBackup]): on by default. */
    var autoBackup: Boolean
        get() = autoBackupState
        set(v) {
            autoBackupState = v
            persistence?.setSetting("autoBackup", v.toString())
        }

    /**
     * Labs: the dots of the spaces on Tasks, Notes, Focus and Timeline too, as Add has them. Kept under the name it had as the shared
     * space navigation, so who had that on has the dots again.
     */
    var spaceDots: Boolean
        get() = spaceDotsState
        set(v) {
            spaceDotsState = v
            persistence?.setSetting("sharedSpaceNavigation", v.toString())
        }

    /** A pull down at the top of a page opens Search. */
    var pullToSearch: Boolean
        get() = pullToSearchState
        set(v) {
            pullToSearchState = v
            persistence?.setSetting("pullToSearch", v.toString())
        }

    /** The language dictation was last in ("en", "it"), or "" for the phone's first. */
    var speechLanguage: String
        get() = speechLanguageState
        set(v) {
            speechLanguageState = v
            persistence?.setSetting("speechLanguage", v)
        }

    /** What swiping a task to the left does (Snooze a day, by default). */
    var swipeLeft: SwipeAction
        get() = swipeLeftState
        set(v) {
            swipeLeftState = v
            persistence?.setSetting("swipeLeft", v.name)
        }

    /** The filters of Tasks, kept as they were left (completed tasks stay hidden until they are shown again). */
    var taskFilters: TaskFilters
        get() = taskFiltersState
        set(v) {
            taskFiltersState = v
            persistence?.setSetting("tasksProject", choice(v.project))
            persistence?.setSetting("tasksPrio", v.prio.toString())
            persistence?.setSetting("tasksWho", choice(v.who))
            persistence?.setSetting("tasksDay", v.day.name)
            persistence?.setSetting("tasksStatus", v.status?.name.orEmpty())
            persistence?.setSetting("tasksHideDone", v.hideDone.toString())
        }

    /** The filters of Notes and its archive; templates have their own. */
    var noteFilters: NoteFilters
        get() = noteFiltersState
        set(v) {
            noteFiltersState = v
            noteFilterSettings().forEach { (k, value) -> persistence?.setSetting(k, value) }
        }

    /** The filters kept for Notes, to apply with a tap. */
    var savedNoteFilters: SavedNoteFilters
        get() = savedNoteFiltersState
        set(v) {
            savedNoteFiltersState = v
            persistence?.setSetting("savedNoteFilters", v.encode())
        }

    /** The filters of the tab of Notes not shown, kept for when it is shown again. */
    private var otherNotesTab: NoteFilters?
        get() = otherNotesTabState
        set(v) {
            otherNotesTabState = v
            persistence?.setSetting("notesOtherTab", v?.let(::encodeTabFilters).orEmpty())
        }

    /**
     * Notes shows [tab] (bookmarks, or the notes for any other kind): each tab has filters of its own, those of the one
     * left are kept for when it comes back. The project, the menu's choice, stays.
     */
    fun showNotesTab(tab: NoteKind) {
        val now = noteFiltersState
        if (notesTab(now.kind) == notesTab(tab)) {
            if (now.kind != notesTab(tab)) noteFilters = now.copy(kind = notesTab(tab))
            return
        }
        val left = otherNotesTabState
        otherNotesTab = now.leaving
        noteFilters = now.inTab(tab, left)
    }

    private fun noteFilterSettings() = mapOf(
        "notesKind" to noteFiltersState.kind.name, "notesPin" to noteFiltersState.pin.name,
        "notesProject" to choice(noteFiltersState.project), "notesTag" to choice(noteFiltersState.tag),
        "notesContent" to noteFiltersState.content.name,
    )

    /** A filter that may be "any" (null), as a setting: "*" for any, "=" and the value otherwise ("=" alone is empty). */
    private fun choice(v: String?) = if (v == null) "*" else "=$v"
    private fun choiceOf(s: String?) = s?.takeIf { it.startsWith("=") }?.substring(1)

    private var themeState = ThemeMode.System
    private var noteFontState = NoteFont.Default

    /** The typeface of notes; the UI applies it. */
    var noteFont: NoteFont
        get() = noteFontState
        set(v) {
            noteFontState = v
            persistence?.setSetting("noteFont", v.key)
        }

    /** Light, dark or as the phone (the default); the UI applies it. */
    var theme: ThemeMode
        get() = themeState
        set(v) {
            themeState = v
            persistence?.setSetting("theme", v.name.lowercase())
        }

    /**
     * What has been deleted in the last [TRASH_DAYS] days, newest first: Profile → Trash, or Undo on the toast. Read the
     * first time something needs it, since it holds whole tasks and notes to decode: a change or a screen that doesn't
     * touch it doesn't pay for it. What is older is left out here, and forgotten in the database the next time the
     * trash is saved, or as the app starts ([startUp]).
     */
    val trash: MutableList<Trashed> by lazy {
        persistence?.loadTrash().orEmpty().toMutableList().also { if (it.removeAll(::expired)) trashExpired = true }
    }

    /** Whether reading [trash] left out something too old, still in the database. */
    private var trashExpired = false

    /**
     * Tasks or notes already here before the user has a name (an install older than 0.9, or a backup restored on
     * the welcome screen): the welcome screen says they stay.
     */
    val hasOwnData: Boolean get() = tasks.isNotEmpty() || notes.isNotEmpty()

    init {
        val savedSpaces = persistence?.loadSpaces()
        val savedProjects = persistence?.loadProjects()
        projects.addAll(savedProjects.orEmpty())
        if (savedSpaces.isNullOrEmpty()) {
            // a new start, or tasks with no saved spaces: from before 0.10, when the three spaces were fixed
            val newStart = tasks.isEmpty() && notes.isEmpty() && tasksUnsaved && notesUnsaved
            setSpaces(savedSpaces ?: if (newStart) defaultSpaces() else legacySpaces())
            saveSpaces()
            markSaved()
        } else {
            // as they were saved: what older versions left to fix is fixed as the app starts (startUp)
            spaces.clear()
            spaces.addAll(savedSpaces)
        }
        if (savedProjects == null) saveProjects()
        val savedPlaces = persistence?.loadPlaces()
        places.addAll(savedPlaces.orEmpty())
        if (savedPlaces == null) savePlaces()
        loadSettings()
    }

    /**
     * What the app does once as it starts, before anything reads the data: fixes what older versions (or an old
     * backup) left ([repair]), and forgets what has been in the trash too long. Loading the data for a change or a
     * screen does neither.
     */
    fun startUp() {
        repair()
        markSaved()
        val kept = trash
        if (trashExpired) persistence?.saveTrash(kept.toList())
    }

    /** Saves the lists never saved (empty ones), so that the next start knows it isn't a new one. */
    private fun markSaved() {
        if (tasksUnsaved) {
            saveTasks()
            tasksUnsaved = false
        }
        if (notesUnsaved) {
            saveNotes()
            notesUnsaved = false
        }
    }

    /**
     * Fixes what data from older versions can have, saving what it changes: a space for every task, note and project
     * and no two with the same name, a person for every name a task is assigned to, no two projects of a space with
     * the same name, no subtasks of subtasks. The rules keep all of it true as they change the data; what comes from
     * outside (a backup, the trash) is fixed as it comes in.
     */
    private fun repair() {
        val before = spaces.toList()
        setSpaces(before)
        peopleOfTasks()
        if (spaces != before) saveSpaces()
        if (mergeSameNameProjects()) {
            saveProjects()
            saveTasks()
            saveNotes()
        }
        if (flattenSubtasks()) saveTasks()
    }

    /**
     * Puts [list] in [spaces], with a space for every task, note and project. Names are made unique: data from before
     * 0.14 (or an old backup) can have two spaces with the same name, and the second gets a number.
     */
    private fun setSpaces(list: List<Space>) {
        val all = mutableListOf<Space>()
        list.forEach { s -> all += s.copy(name = freeSpaceName(s.name.ifBlank { "Space ${all.size + 1}" }, all.map { it.name })) }
        (tasks.map { it.space } + notes.map { it.space } + projects.map { it.space }).distinct().filter { id -> all.none { it.id == id } }.forEach { id ->
            all += Space(freeSpaceName("Space ${all.size + 1}", all.map { it.name }), all.size % PALETTE_COUNT, id = id)
        }
        if (all.isEmpty()) all += defaultSpaces()
        spaces.clear()
        spaces.addAll(all)
    }

    /**
     * Subtasks of subtasks (possible before tasks were limited to two levels) move up under their top-level
     * task. Returns whether anything changed.
     */
    private fun flattenSubtasks(): Boolean {
        var changed = false
        tasks.toList().forEach { t ->
            if (t.parentId != null && task(t.parentId)?.parentId != null) {
                val top = ancestors(t.id).firstOrNull()
                val i = tasks.indexOfFirst { it.id == t.id }
                // a loop in the data has no top: the task just becomes top-level
                tasks[i] = t.copy(parentId = top?.takeIf { it.parentId == null }?.id)
                changed = true
            }
        }
        return changed
    }

    /**
     * Projects of a space with the same name ([sameProjectName]; possible before names were checked, or when a
     * space's projects moved into another) become one: the first keeps its place and takes the others' tasks and
     * notes. Returns whether anything changed. Those in [moved] have just arrived, so the one already there stays: the
     * account has it in that space, and would refuse another by its name there while the space they came from goes,
     * taking them with it.
     */
    private fun mergeSameNameProjects(moved: Set<ProjectId> = emptySet()): Boolean {
        val kept = mutableListOf<Project>()
        val into = mutableMapOf<ProjectId, ProjectId>()
        projects.sortedBy { it.id in moved }.forEach { p ->
            val same = kept.firstOrNull { it.space == p.space && sameProjectName(it.name, p.name) }
            if (same == null) kept += p else into[p.id] = same.id
        }
        if (into.isEmpty()) return false
        projects.removeAll { it.id in into }
        tasks.forEachIndexed { i, t -> t.projectId?.let(into::get)?.let { tasks[i] = t.copy(projectId = it) } }
        notes.forEachIndexed { i, n -> n.projectId?.let(into::get)?.let { notes[i] = n.copy(projectId = it) } }
        return true
    }

    /** Reads every preference, in one reading of the saved ones (defaults where none is saved). */
    private fun loadSettings(get: (String) -> String? = persistence?.allSettings().orEmpty()::get) {
        navigationState = NavigationPreferences.read(get("navigationOrder"), get("navigationHidden"))
        recentSearchesState = readRecentSearches(get("recentSearches"))
        spaceState = get("space")?.let(::SpaceId)?.takeIf { spaceOf(it) != null } ?: spaces.first().id
        keyboardBarState = get("keyboardBar") != "false"
        legacyNameState = get("profileName")
        firstNameState = get("user_first").orEmpty()
        lastNameState = get("user_last").orEmpty()
        showAddTilesState = get("taskTiles") != "false"
        keyboardOnAddState = get("keyboardOnAdd") != "false"
        showShortcutTilesState = get("shortcutTiles") != "false"
        quickToggleOrderState = QuickToggleOrder.read(get("quickToggleOrder"))
        themeState = ThemeMode.entries.firstOrNull { it.name.equals(get("theme"), ignoreCase = true) } ?: ThemeMode.System
        notesLayoutState = NotesLayout.read(get("notesLayout"))
        timelineShowAllState = get("timelineShowAll") == "true"
        timelineCalendarsState = readCalendars(get("timelineCalendars"))
        othersTasksState = get("othersTasks") == "true"
        // Pallino in extra high colour, chosen before themes took the colour, is Fireworks
        appThemeState = AppTheme.read(get("appTheme"), materialYou = get("materialYou") == "true", colour = get("colour"))
        noteFontState = NoteFont.read(get("noteFont"))
        reminderLeadState = get("reminderLead").let { if (it == "off") null else it?.toIntOrNull() ?: 0 }
        summaryAtState = get("summary")?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
        eveningAtState = get("evening")?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
        localModelState = LocalModel.entries.firstOrNull { it.name == get("localModel") } ?: LocalModel.Gemma4E2B
        tidyOnSaveState = get("tidyOnSave") == "true"
        // one choice since 0.x: before it, read from the extraction mode and the steps sent to the cloud
        aiModeState = AiMode.read(get("aiMode"), get("extractionMode"), get("aiCloudSteps"), tidyOnSaveState)
        tidyAiWinsState = get("tidyAiWins") == "true"
        dayPartsState = DayParts.read(get("dayParts"))
        pomodoroState = PomodoroLengths.read(get("pomodoro"))
        swipeLeftState = SwipeAction.entries.firstOrNull { it.name == get("swipeLeft") } ?: SwipeAction.Snooze
        autoBackupState = get("autoBackup") != "false"
        spaceDotsState = get("sharedSpaceNavigation") == "true"
        pullToSearchState = get("pullToSearch") != "false"
        speechLanguageState = get("speechLanguage").orEmpty()
        noteFiltersState = NoteFilters(
            kind = NoteKind.entries.firstOrNull { it.name == get("notesKind") } ?: NoteKind.Any,
            pin = NotePin.entries.firstOrNull { it.name == get("notesPin") } ?: NotePin.Any,
            project = choiceOf(get("notesProject")), tag = choiceOf(get("notesTag")),
            content = NoteContent.entries.firstOrNull { it.name == get("notesContent") } ?: NoteContent.Any,
        )
        savedNoteFiltersState = SavedNoteFilters.read(get("savedNoteFilters"))
        otherNotesTabState = decodeTabFilters(get("notesOtherTab"))
        overviewSpaceState = get("tasksSpace")?.takeIf { it.isNotEmpty() }?.let(::SpaceId)?.takeIf { spaceOf(it) != null }
        val none = TaskFilters()
        taskFiltersState = TaskFilters(
            project = choiceOf(get("tasksProject")),
            prio = get("tasksPrio")?.toIntOrNull()?.takeIf { it in 0..NO_PRIORITY } ?: none.prio,
            who = choiceOf(get("tasksWho")),
            day = DayFilter.entries.firstOrNull { it.name == get("tasksDay") } ?: none.day,
            // done is the switch's: only to do and in progress are kept
            status = TaskStatus.entries.firstOrNull { it.name == get("tasksStatus") && it != TaskStatus.Done },
            hideDone = get("tasksHideDone")?.toBooleanStrictOrNull() ?: none.hideDone,
        )
    }

    /**
     * First launch (or after Erase data): who the user is. What is here stays: nothing (Personal alone), the data of
     * an old install, or a backup restored from the welcome screen. The sample data is a file to import
     * (demo/pallino-demo.json).
     */
    fun completeOnboarding(first: String, last: String) {
        firstName = first.trim()
        lastName = last.trim()
    }

    /** Deletes every task, note, project and preference on this phone; the welcome screen comes back. */
    fun eraseAll() {
        tasks.clear()
        notes.clear()
        projects.clear()
        places.clear()
        savePlaces()
        setSpaces(defaultSpaces())
        saveTasks()
        saveNotes()
        saveSpaces()
        saveProjects()
        persistence?.clearSettings()
        loadSettings { null }
        trash.clear()
        saveTrash()
    }

    /** Every preference, for a backup. */
    fun settingsSnapshot(): Map<String, String> = persistence?.allSettings() ?: buildMap {
        put("space", spaceState.value)
        put("keyboardBar", keyboardBarState.toString())
        put("user_first", firstNameState)
        put("user_last", lastNameState)
        put("taskTiles", showAddTilesState.toString())
        put("keyboardOnAdd", keyboardOnAddState.toString())
        put("shortcutTiles", showShortcutTilesState.toString())
        put("quickToggleOrder", quickToggleOrderState.encode())
        put("theme", themeState.name.lowercase())
        put("colour", appThemeState.colour.key)
        put("lowColour", (appThemeState.colour == ColourMode.Low).toString())
        put("notesLayout", notesLayoutState.key)
        put("timelineShowAll", timelineShowAllState.toString())
        put("timelineCalendars", encodeCalendars(timelineCalendarsState))
        put("othersTasks", othersTasksState.toString())
        put("appTheme", appThemeState.key)
        put("materialYou", (appThemeState == AppTheme.MaterialYou).toString())
        put("noteFont", noteFontState.key)
        put("reminderLead", reminderLeadState?.toString() ?: "off")
        put("summary", summaryAtState?.toString() ?: "off")
        put("evening", eveningAtState?.toString() ?: "off")
        put("aiMode", aiModeState.name)
        // as earlier versions read it, for a backup restored there
        put("extractionMode", if (aiModeState == AiMode.Off) "Rules" else "Ai")
        put("localModel", localModelState.name)
        put("aiCloudSteps", if (aiModeState == AiMode.Cloud) encodeAiSteps(AiStep.entries.toSet()) else "")
        put("tidyOnSave", tidyOnSaveState.toString())
        put("tidyAiWins", tidyAiWinsState.toString())
        put("dayParts", dayPartsState.encode())
        put("pomodoro", pomodoroState.encode())
        put("swipeLeft", swipeLeftState.name)
        put("autoBackup", autoBackupState.toString())
        put("sharedSpaceNavigation", spaceDotsState.toString())
        put("pullToSearch", pullToSearchState.toString())
        put("speechLanguage", speechLanguageState)
        put("tasksSpace", overviewSpaceState?.value.orEmpty())
        putAll(noteFilterSettings())
        put("savedNoteFilters", savedNoteFiltersState.encode())
        put("notesOtherTab", otherNotesTabState?.let(::encodeTabFilters).orEmpty())
        putAll(navigationState.settings())
        put("recentSearches", JSONArray(recentSearchesState).toString())
    }

    /**
     * Replaces everything with a backup. Backups older than 0.10 have no spaces: the three fixed ones of then are used.
     * With no [settings] (the demo) the preferences, and the user, stay as they are.
     */
    fun replaceAll(
        newTasks: List<Task>,
        newNotes: List<Note>,
        settings: Map<String, String>?,
        newSpaces: List<Space>,
        newProjects: List<Project> = emptyList(),
        newPlaces: List<Place> = emptyList(),
    ) {
        places.clear()
        places.addAll(newPlaces)
        savePlaces()
        refreshToday()
        tasks.clear()
        tasks.addAll(newTasks)
        notes.clear()
        notes.addAll(newNotes)
        projects.clear()
        projects.addAll(newProjects)
        setSpaces(newSpaces)
        peopleOfTasks()
        flattenSubtasks()
        mergeSameNameProjects()
        // the notes before the tasks that point to them
        saveNotes()
        saveTasks()
        saveSpaces()
        saveProjects()
        if (settings != null) takeSettings(settings)
        keepAddOnASpace()
    }

    /** [settings] in place of the phone's preferences, and of the user. */
    private fun takeSettings(settings: Map<String, String>) {
        persistence?.clearSettings()
        settings.forEach { (k, v) -> persistence?.setSetting(k, v) }
        loadSettings { settings[it] }
    }

    /**
     * Adds a backup to what is here: nothing on the phone is changed or deleted. Its spaces and projects join the ones
     * with the same name, its places the known ones; tasks get new ids, and a note whose id another note has gets a
     * new one. What is already here as in the backup is not added again (a note with the same id and content, a task
     * the same in all but its id), so importing a file twice adds nothing. A phone with nothing on it (only the
     * Personal space it starts with) takes the backup's spaces in their order. The preferences stay, unless there is
     * no user yet (the welcome screen): then they come with the backup. Returns how many tasks and notes were added.
     */
    fun importBackup(b: Backup.Contents): Pair<Int, Int> {
        val empty = tasks.isEmpty() && notes.isEmpty() && projects.isEmpty() && trash.isEmpty() &&
            spaces.map { it.copy(id = NO_SPACE) } == defaultSpaces().map { it.copy(id = NO_SPACE) }
        if (empty) spaces.clear()
        // a space for every task, note and project, as when a backup replaces everything
        val theirs = b.spaces.toMutableList()
        (b.tasks.map { it.space } + b.notes.map { it.space } + b.projects.map { it.space }).distinct().filter { id -> theirs.none { it.id == id } }
            .forEach { id -> theirs += Space("Space ${theirs.size + 1}", theirs.size % PALETTE_COUNT, id = id) }
        val spaceOf = theirs.associate { it.id to joinSpace(it) }
        if (spaces.isEmpty()) spaces.addAll(defaultSpaces())

        val projectOf = b.projects.associate { p ->
            val space = spaceOf.getValue(p.space)
            val here = projects.firstOrNull { it.id == p.id && it.space == space }
                ?: projects.firstOrNull { it.space == space && sameProjectName(it.name, p.name) }
                ?: Project(p.id.takeIf { id -> projects.none { it.id == id } } ?: ProjectId.new(), space, p.name.trim(), p.icon).also { projects += it }
            p.id to here.id
        }
        b.places.filter { p -> places.none { it.name.equals(p.name, ignoreCase = true) } }
            .forEach { p -> places += p.copy(id = p.id.takeIf { id -> places.none { it.id == id } } ?: PlaceId.new()) }

        val noteOf = mutableMapOf<NoteId, NoteId>()
        val newNotes = mutableListOf<Note>()
        b.notes.forEach { n ->
            val m = n.copy(space = spaceOf.getValue(n.space), projectId = n.projectId?.let(projectOf::get))
            val here = notes.firstOrNull { it.id == n.id }
            // the same note, whether or not one of the two knows when it was made (older backups don't)
            if (here != null && here.copy(createdAt = null) == m.copy(createdAt = null)) noteOf[n.id] = n.id
            else m.copy(id = n.id.takeIf { id -> here == null && newNotes.none { it.id == id } } ?: NoteId.new()).let { newNotes += it; noteOf[n.id] = it.id }
        }

        val byId = b.tasks.associateBy { it.id }
        val taskOf = mutableMapOf<TaskId, TaskId>()
        val added = mutableMapOf<TaskId, Task>()
        val matched = mutableSetOf<TaskId>()
        // parents first, so that their subtasks know their new id
        b.tasks.sortedBy { t -> generateSequence(t) { byId[it.parentId] }.take(b.tasks.size).count() }.forEach { t ->
            val m = t.copy(
                space = spaceOf.getValue(t.space), projectId = t.projectId?.let(projectOf::get),
                noteId = t.noteId?.let(noteOf::get), parentId = t.parentId?.let(taskOf::get),
            )
            val here = tasks.firstOrNull { it.id !in matched && it == m.copy(id = it.id) }
            if (here != null) {
                matched += here.id
                taskOf[t.id] = here.id
            } else m.copy(id = TaskId.new()).let { added[t.id] = it; taskOf[t.id] = it.id }
        }
        notes.addAll(0, newNotes)
        // in the backup's order, above what is here
        tasks.addAll(0, b.tasks.mapNotNull { added[it.id] })
        peopleOfTasks()
        flattenSubtasks()
        // the notes before the tasks that point to them
        saveNotes()
        saveTasks()
        saveSpaces()
        saveProjects()
        savePlaces()
        if (!hasUser) b.settings?.let(::takeSettings)
        keepAddOnASpace()
        return added.size to newNotes.size
    }

    /**
     * The id of the space with [s]'s name, which takes the people it doesn't have and [s]'s prompt if it has none;
     * without one, [s] is added at the end (with a new id if its own is taken).
     */
    private fun joinSpace(s: Space): SpaceId {
        val i = spaces.indexOfFirst { sameSpaceName(it.name, s.name) }
        if (i < 0) {
            val id = s.id.takeIf { spaceOf(it) == null } ?: SpaceId.new()
            spaces += s.copy(name = freeSpaceName(s.name.ifBlank { "Space ${spaces.size + 1}" }, spaces.map { it.name }), id = id)
            return id
        }
        val here = spaces[i]
        val people = s.people.filter { p -> here.people.none { personKey(it.name) == personKey(p.name) } }
        spaces[i] = here.copy(prompt = here.prompt.ifBlank { s.prompt }, people = here.people + people)
        return here.id
    }

    /**
     * Adds notes read from Markdown files to [space] (the files don't say which space they're from). The tasks
     * listed in their front matter are linked when a task with that title exists in the space, otherwise created.
     */
    fun importNotes(imported: List<ImportedNote>, space: SpaceId): Int {
        imported.forEach { m ->
            val project = m.project?.let { name -> addProject(space, name) }
            val n = addNote(Note(NoteId.new(), space, m.title, m.body, tags = m.tags, projectId = project?.id, type = m.type))
            (if (n.isTemplate) emptyList() else m.tasks).forEach { title ->
                val i = tasks.indexOfFirst { it.space == space && it.title.equals(title, true) && it.noteId == null }
                if (i >= 0) tasks[i] = tasks[i].copy(noteId = n.id) else tasks.add(0, Task(TaskId.new(), space, title, day = currentDay(), who = ME, noteId = n.id, projectId = project?.id))
            }
        }
        saveTasks()
        return imported.size
    }

    private fun saveTasks() {
        persistence?.saveTasks(tasks.toList())
    }

    private fun saveNotes() = persistence?.saveNotes(notes.toList())

    // ---------------------------------------------------------------- tasks in notes

    /**
     * Writes the block of [taskId] in note [noteId], on the line of place [at] of its text; the task, made for the note,
     * belongs to it and takes its tags after its own.
     */
    fun addTaskBlock(noteId: NoteId, at: Int, taskId: TaskId) {
        val n = note(noteId) ?: return
        val i = tasks.indexOfFirst { it.id == taskId }
        if (i < 0 || n.isTemplate) return
        val t = tasks[i]
        tasks[i] = t.copy(noteId = noteId, tags = capTags(t.tags + n.tags))
        saveTasks()
        updateNote(n.copy(body = withTaskBlockAt(n.body, at, t.id, t.title).first))
    }

    /** The notes with a block of task [id] in them, with their index. */
    private fun notesWithTask(id: TaskId): List<Int> {
        val mark = TASK_REF_OPEN + id.value + "|"
        return notes.indices.filter { mark in notes[it].body }
    }

    /** The blocks of task [id] keep its new [title], for where the task isn't: the notes saved. */
    private fun retitleTaskBlocks(id: TaskId, title: String) {
        val changed = notesWithTask(id).filter { i ->
            val n = notes[i]
            val body = withRefRetitled(n.body, id, title)
            (body != n.body).also { if (it) notes[i] = n.copy(body = body) }
        }
        if (changed.isNotEmpty()) saveNotes()
    }

    /** The blocks of tasks [gone] (deleted) are plain to-dos again, ticked when the task was done: the notes saved. */
    private fun unlinkTaskBlocks(gone: Collection<Task>) {
        var changed = false
        gone.forEach { t ->
            notesWithTask(t.id).forEach { i ->
                notes[i] = notes[i].copy(body = withRefUnlinked(notes[i].body, t.id, t.done))
                changed = true
            }
        }
        if (changed) saveNotes()
    }
    private fun saveSpaces() = persistence?.saveSpaces(spaces.toList())
    private fun saveProjects() = persistence?.saveProjects(projects.toList())
    private fun savePlaces() = persistence?.savePlaces(places.toList())

    // ---------------------------------------------------------------- known locations

    val placeNames: List<String> get() = places.map { it.name }

    /** Adds a known location; false if the name is empty or already there. */
    fun addPlace(name: String): Boolean {
        val n = name.trim()
        if (n.isEmpty() || places.any { it.name.equals(n, true) }) return false
        places.add(Place(PlaceId.new(), n))
        savePlaces()
        return true
    }

    fun renamePlace(id: PlaceId, name: String) {
        val i = places.indexOfFirst { it.id == id }
        val n = name.trim()
        if (i < 0 || n.isEmpty() || places.any { it.id != id && it.name.equals(n, true) }) return
        places[i] = places[i].copy(name = n)
        savePlaces()
    }

    /** Forgets a known location; tasks keep the place name they were saved with. */
    fun deletePlace(id: PlaceId) {
        places.removeAll { it.id == id }
        savePlaces()
    }

    // ---------------------------------------------------------------- spaces and projects

    /** Whether a space other than [except] is already called [name] (ignoring case and the spaces around it). */
    fun spaceNameTaken(name: String, except: SpaceId? = null): Boolean =
        spaces.any { s -> s.id != except && sameSpaceName(s.name, name) }

    /** Adds a space at the end and returns its id. A name already in use gets a number: "New space 2". */
    fun addSpace(name: String, palette: Int): SpaceId {
        val s = Space(freeSpaceName(name, spaces.map { it.name }), palette)
        spaces.add(s)
        saveSpaces()
        return s.id
    }

    /**
     * Saves a change to space [id]. Its name must be free: an empty name, or one another space already has, is not
     * taken (the old name stays) and the result is false.
     */
    fun updateSpace(id: SpaceId, space: Space): Boolean {
        val index = spaceIndex(id)
        if (index < 0) return false
        val name = space.name.trim()
        val ok = name.isNotEmpty() && !spaceNameTaken(name, except = id)
        spaces[index] = space.copy(name = if (ok) name else spaces[index].name, id = id)
        saveSpaces()
        return ok
    }

    /**
     * Space [id] as the Pallino Cloud account has it: its name, colour and prompt, keeping its people and its place; added
     * at the end when there is none, not counting [com.gabriele.pallino.data.spaces.MAX_SPACES] (an account can bring
     * more, as an import can). A name another space here has gets a number.
     */
    fun takeSpace(id: SpaceId, name: String, palette: Int, prompt: String) {
        val index = spaceIndex(id)
        val free = freeSpaceName(name.trim().ifEmpty { "Space" }, spaces.filter { it.id != id }.map { it.name })
        val colour = palette.coerceIn(0, PALETTE_COUNT - 1)
        if (index < 0) spaces.add(Space(free, colour, prompt, id = id))
        else spaces[index] = spaces[index].copy(name = free, palette = colour, prompt = prompt)
        saveSpaces()
    }

    /** Moves the space at position [from] to position [to] (the order of the dots on Add and of every space list). */
    fun moveSpace(from: Int, to: Int) {
        if (from !in spaces.indices || to !in spaces.indices || from == to) return
        val moved = spaces.toMutableList().apply { add(to, removeAt(from)) }
        spaces.clear()
        spaces.addAll(moved)
        saveSpaces()
    }

    fun spaceIsEmpty(id: SpaceId) = tasks.none { it.space == id } && notes.none { it.space == id }

    /**
     * Removes space [id]. Its tasks, notes and projects move to space [moveTo], or are deleted with it when [moveTo] is
     * null; all of it goes to the trash, unless [toTrash] is false (a shared space this account is out of, with nothing
     * of its own in it). The last space can't be removed.
     */
    fun deleteSpace(id: SpaceId, moveTo: SpaceId? = null, toTrash: Boolean = true): Boolean {
        val index = spaceIndex(id)
        if (spaces.size <= 1 || index < 0 || moveTo == id || (moveTo != null && spaceOf(moveTo) == null)) return false
        // into the trash: the space, and (when not moved) what was in it, with the links others had to it
        val gone = spaces[index]
        val goneTasks = if (moveTo == null) tasks.filter { it.space == id } else emptyList()
        val goneTaskIds = goneTasks.map { it.id }.toSet()
        val goneNotes = if (moveTo == null) notes.filter { it.space == id } else emptyList()
        val goneNoteIds = goneNotes.map { it.id }.toSet()
        val goneProjects = if (moveTo == null) projects.filter { it.space == id } else emptyList()
        val relinks = tasks.filter { it.space != id || moveTo != null }.flatMap { t ->
            listOfNotNull(
                t.parentId?.takeIf { it in goneTaskIds }?.let { Relink(LinkField.Parent, it.value, null, taskId = t.id) },
                t.noteId?.takeIf { it in goneNoteIds }?.let { Relink(LinkField.Note, it.value, null, taskId = t.id) },
            )
        }
        val content = listOfNotNull(
            goneTasks.size.takeIf { it > 0 }?.let { "$it " + if (it == 1) "task" else "tasks" },
            goneNotes.size.takeIf { it > 0 }?.let { "$it " + if (it == 1) "note" else "notes" },
        )
        if (toTrash) toTrash(
            Trashed(
                "Space “${gone.name}”" + if (content.isEmpty()) "" else " with " + content.joinToString(" and "),
                tasks = goneTasks, taskIndex = tasks.indexOfFirst { it.id in goneTaskIds }.coerceAtLeast(0),
                notes = goneNotes, noteIndex = notes.indexOfFirst { it.id in goneNoteIds }.coerceAtLeast(0),
                projects = goneProjects, projectIndex = projects.indexOfFirst { it.space == id }.coerceAtLeast(0),
                space = gone, relinks = relinks,
            ),
        )
        if (moveTo != null) {
            val moved = projects.filter { it.space == id }.map { it.id }.toSet()
            tasks.forEachIndexed { i, t -> if (t.space == id) tasks[i] = t.copy(space = moveTo) }
            notes.forEachIndexed { i, n -> if (n.space == id) notes[i] = n.copy(space = moveTo) }
            projects.forEachIndexed { i, p -> if (p.space == id) projects[i] = p.copy(space = moveTo) }
            // a project the other space already has by that name joins it
            mergeSameNameProjects(moved)
        } else {
            tasks.removeAll { it.id in goneTaskIds }
            // subtasks left behind in other spaces become top-level
            tasks.forEachIndexed { i, t -> if (t.parentId in goneTaskIds) tasks[i] = t.copy(parentId = null) }
            notes.removeAll { it.id in goneNoteIds }
            tasks.forEachIndexed { i, t -> if (t.noteId in goneNoteIds) tasks[i] = t.copy(noteId = null) }
        }
        projects.removeAll { it.space == id }
        spaces.removeAt(index)
        if (spaceState == id) {
            spaceState = moveTo ?: spaces.first().id
            persistence?.setSetting("space", spaceState.value)
        }
        // the overviews showing the space that went show them all
        if (overviewSpaceState == id) overviewSpace = null
        saveTasks()
        saveNotes()
        saveProjects()
        saveSpaces()
        return true
    }

    fun projectsIn(space: SpaceId): List<Project> = projects.filter { it.space == space }

    fun project(id: ProjectId?): Project? = id?.let { pid -> projects.firstOrNull { it.id == pid } }

    /** Whether a project of [space] other than [except] is already called [name] ([sameProjectName]). */
    fun projectNameTaken(space: SpaceId, name: String, except: ProjectId? = null): Boolean =
        projectsIn(space).any { it.id != except && sameProjectName(it.name, name) }

    /** Adds a project to [space]; names are unique in a space, so one it already has by that name is returned instead. */
    fun addProject(space: SpaceId, name: String): Project {
        projectsIn(space).firstOrNull { sameProjectName(it.name, name) }?.let { return it }
        // the icon its name suggests, if any ("Exams" a graduation cap); the user can change it
        val p = Project(ProjectId.new(), space, name.trim(), ProjectIconKeys.suggest(name).orEmpty())
        projects.add(p)
        saveProjects()
        return p
    }

    /** A new name for a project; false (and the old name stays) when it is empty or another project of its space has it. */
    fun renameProject(id: ProjectId, name: String): Boolean {
        val i = projects.indexOfFirst { it.id == id }
        if (i < 0 || name.isBlank() || projectNameTaken(projects[i].space, name, except = id)) return false
        projects[i] = projects[i].copy(name = name.trim())
        saveProjects()
        return true
    }

    /** The project's icon, by its key; empty for none. False when there is no such project. */
    fun setProjectIcon(id: ProjectId, icon: String): Boolean {
        val i = projects.indexOfFirst { it.id == id }
        if (i < 0) return false
        projects[i] = projects[i].copy(icon = icon)
        saveProjects()
        return true
    }

    // ---------------------------------------------------------------- people of a space

    /** The names of the space's people. */
    fun peopleIn(space: SpaceId): List<String> = spaceOf(space)?.people.orEmpty().map { it.name }

    /** The person of [space] called [name], with their role there. */
    fun personIn(space: SpaceId, name: String): Person? = spaceOf(space)?.people?.firstOrNull { it.name == name }

    /**
     * Who [who] is in [space]: you for your first name, the person with that name (as it is written there), or a new
     * person of the space, the way an &word makes a project. Nobody ("") when the space has no room for a new one.
     */
    fun resolvePerson(space: SpaceId, who: String): String {
        val found = personFor(space, who)
        val isNew = found.isNotEmpty() && found != ME && peopleIn(space).none { it == found }
        return if (isNew && !addPerson(space, found)) "" else found
    }

    /** Who [who] is in [space], without adding anyone: you, the person as written there, or the name as typed. */
    fun personFor(space: SpaceId, who: String): String {
        val name = who.trim()
        if (name.isEmpty() || name == ME) return name
        if (firstName.isNotBlank() && personKey(name) == personKey(firstName)) return ME
        peopleIn(space).firstOrNull { personKey(it) == personKey(name) }?.let { return it }
        // "@anna" for "Anna Maria": the only person whose first name it is
        return peopleIn(space).filter { personKey(it.substringBefore(' ')) == personKey(name) }.singleOrNull() ?: name
    }

    /**
     * Every name a task is assigned to is one of its space's people: for data from before people (v11), an older
     * backup, a task put back from the trash. Removing a person leaves their tasks to nobody, so it holds then too.
     */
    private fun peopleOfTasks() {
        tasks.filter { it.who.isNotEmpty() && it.who != ME }.forEach { t ->
            val i = spaceIndex(t.space).takeIf { it >= 0 } ?: return@forEach
            val s = spaces[i]
            if (s.people.none { personKey(it.name) == personKey(t.who) }) spaces[i] = s.copy(people = s.people + Person(t.who))
        }
    }

    private fun knowWho(t: Task): Task = if (t.who.isEmpty() || t.who == ME) t else t.copy(who = resolvePerson(t.space, t.who))

    private fun tidyName(s: String) = s.trim().replace(SPACES, " ")

    /** Adds [name] to the space's people, with their [role] there; false when it is empty, already there, or the space is full. */
    fun addPerson(space: SpaceId, name: String, role: String = ""): Boolean {
        val n = tidyName(name)
        val i = spaceIndex(space).takeIf { it >= 0 } ?: return false
        val s = spaces[i]
        if (n.isEmpty() || n.equals(ME, true) || s.people.any { personKey(it.name) == personKey(n) } || s.people.size >= MAX_PEOPLE) return false
        spaces[i] = s.copy(people = s.people + Person(n, tidyName(role)))
        saveSpaces()
        return true
    }

    /**
     * Changes a person of the space: their name (the space's tasks assigned to them follow) and their role there.
     * False if the name is empty or another person has it.
     */
    fun editPerson(space: SpaceId, old: String, name: String, role: String): Boolean {
        val n = tidyName(name)
        val index = spaceIndex(space).takeIf { it >= 0 } ?: return false
        val s = spaces[index]
        if (n.isEmpty() || n.equals(ME, true) || s.people.any { it.name != old && personKey(it.name) == personKey(n) }) return false
        spaces[index] = s.copy(people = s.people.map { if (it.name == old) Person(n, tidyName(role)) else it })
        if (n != old) tasks.forEachIndexed { i, t -> if (t.space == space && t.who == old) tasks[i] = t.copy(who = n) }
        saveSpaces()
        saveTasks()
        return true
    }

    /** A new name for a person of the space, keeping their role. */
    fun renamePerson(space: SpaceId, old: String, name: String): Boolean =
        editPerson(space, old, name, personIn(space, old)?.role.orEmpty())

    /**
     * Takes [name] out of the space's people; the space's tasks assigned to them stay, assigned to nobody. Returns
     * what [restorePerson] needs to put it back (Undo).
     */
    fun removePerson(space: SpaceId, name: String): RemovedPerson? {
        val index = spaceIndex(space).takeIf { it >= 0 } ?: return null
        val s = spaces[index]
        val at = s.people.indexOfFirst { it.name == name }
        if (at < 0) return null
        val ids = tasks.filter { it.space == space && it.who == name }.map { it.id }
        spaces[index] = s.copy(people = s.people.filterNot { it.name == name })
        tasks.forEachIndexed { i, t -> if (t.id in ids) tasks[i] = t.copy(who = "") }
        saveSpaces()
        saveTasks()
        return RemovedPerson(space, s.people[at], at, ids)
    }

    fun restorePerson(r: RemovedPerson) {
        val index = spaceIndex(r.space).takeIf { it >= 0 } ?: return
        val s = spaces[index]
        if (s.people.none { it.name == r.person.name }) {
            spaces[index] = s.copy(people = s.people.toMutableList().apply { add(r.at.coerceIn(0, size), r.person) })
        }
        tasks.forEachIndexed { i, t -> if (t.id in r.taskIds && t.who.isEmpty()) tasks[i] = t.copy(who = r.person.name) }
        saveSpaces()
        saveTasks()
    }

    /**
     * What the user asks for: the project of [space] with that name, made if there is none and the space has fewer than
     * [MAX_PROJECTS]; null when it is full. [addProject] has no limit: an import brings what it has.
     */
    fun makeProject(space: SpaceId, name: String): Project? =
        projectsIn(space).firstOrNull { sameProjectName(it.name, name) }
            ?: if (projectsIn(space).size >= MAX_PROJECTS) null else addProject(space, name)

    /** The project of [space] that "&[token]" names: see [makeProject]. */
    fun resolveProject(space: SpaceId, token: String): Project? = makeProject(space, projectNameFrom(token))

    /** A remote project; joins local aliases while preserving every task and note link. */
    fun takeProject(id: ProjectId, space: SpaceId, name: String, join: Set<ProjectId> = emptySet()) {
        val replaced = join - id
        tasks.forEachIndexed { i, t -> if (t.projectId == id || t.projectId in replaced) tasks[i] = t.copy(projectId = id, space = space) }
        notes.forEachIndexed { i, n -> if (n.projectId == id || n.projectId in replaced) notes[i] = n.copy(projectId = id, space = space) }
        projects.removeAll { it.id in replaced }
        val index = projects.indexOfFirst { it.id == id }
        // the account keeps only the name: the icon chosen here stays
        val project = Project(id, space, name, projects.getOrNull(index)?.icon.orEmpty())
        if (index < 0) projects.add(project) else projects[index] = project
        saveProjects()
        saveTasks()
        saveNotes()
    }

    /** Deletes a project (into the trash); its tasks and notes stay in the space, without a project. */
    fun deleteProject(id: ProjectId): Long? {
        val i = projects.indexOfFirst { it.id == id }
        if (i < 0) return null
        val p = projects[i]
        val relinks = tasks.filter { it.projectId == id }.map { Relink(LinkField.Project, id.value, null, taskId = it.id) } +
            notes.filter { it.projectId == id }.map { Relink(LinkField.Project, id.value, null, noteId = it.id) }
        val named = spaceOf(p.space)?.let { qualifiedProjectName(it.name, p.name) } ?: p.name
        val entry = toTrash(Trashed("Project “$named”", projects = listOf(p), projectIndex = i, relinks = relinks))
        projects.removeAll { it.id == id }
        tasks.forEachIndexed { i, t -> if (t.projectId == id) tasks[i] = t.copy(projectId = null) }
        notes.forEachIndexed { i, n -> if (n.projectId == id) notes[i] = n.copy(projectId = null) }
        saveProjects()
        saveTasks()
        saveNotes()
        return entry
    }

    /** A project belongs to one space: a task or note moved elsewhere leaves it. Tags are [MAX_TAGS] at most. */
    private fun fit(task: Task) = fitTask(task, ::currentDay) { project(it)?.space }
    private fun fit(note: Note) = fitNote(note) { project(it)?.space }

    /** What Focus ranks with: each space's prompt and the project names. */
    fun focusContext() = focusContextOf(spaces, projects)

    // ---------------------------------------------------------------- tasks and notes

    /** Adds a task and returns it with its new id: yours, when it doesn't say who it is for. */
    fun addTask(task: Task): Task {
        val t = fit(knowWho(task.copy(id = TaskId.new(), who = task.who.ifBlank { ME })))
        tasks.add(0, t)
        saveTasks()
        return t
    }

    /** Adds a note (with a fresh UUID, made now) and settles it: its written #tags become its tags. */
    fun addNote(note: Note): Note {
        val n = fit(note.copy(id = NoteId.new(), createdAt = clock.instant()))
        notes.add(0, n)
        commitNote(n.id)
        return notes.first { it.id == n.id }
    }

    /** Saves a separate reusable Markdown copy; the source note and its linked tasks stay as they are. */
    fun saveNoteAsTemplate(id: NoteId): Note? {
        val source = note(id)?.takeUnless { it.isTemplate } ?: return null
        return addNote(source.copy(type = NoteType.Template, pinned = false, archived = false))
    }

    /** Each use gets a new id and independent text, with the template's space, project and tags. */
    fun useTemplate(id: NoteId, now: LocalDateTime = LocalDateTime.now(clock)): Note? {
        val source = note(id)?.takeIf { it.isTemplate } ?: return null
        // "@date" and "@datetime" in it become the day the note is made
        return addNote(source.copy(
            type = NoteType.Note, pinned = false, archived = false,
            title = fillTemplateDates(source.title, now), body = fillTemplateDates(source.body, now),
        ))
    }

    /**
     * Folds note [otherId] into [keepId] (see [mergeNotes]); the other note's tasks move to the kept one and the
     * other note goes to the trash (restoring it takes its tasks back). Returns the kept note.
     */
    fun mergeNotes(keepId: NoteId, otherId: NoteId): Note? {
        val keep = note(keepId) ?: return null
        val other = note(otherId) ?: return null
        if (keep.isTemplate || other.isTemplate) return null
        toTrash(
            Trashed(
                "Note “${other.title.ifBlank { "Untitled" }}”, merged into “${keep.title.ifBlank { "Untitled" }}”",
                notes = listOf(other), noteIndex = notes.indexOf(other),
                relinks = tasks.filter { it.noteId == otherId }.map { Relink(LinkField.Note, otherId.value, keepId.value, taskId = it.id) },
            ),
        )
        updateNote(com.gabriele.pallino.logic.mergeNotes(keep, other))
        tasks.forEachIndexed { i, t -> if (t.noteId == otherId) tasks[i] = t.copy(noteId = keepId) }
        saveTasks()
        notes.removeAll { it.id == otherId }
        saveNotes()
        return note(keepId)
    }

    /**
     * Settles a note after it has been written or edited: the #tags written in the title or text become [Note.tags]
     * and stay in the text (while there is room, [MAX_TAGS]; see [writtenTags]), and an &project puts the note in that
     * project (made if the space doesn't have it yet). Tags kept apart from the text by older versions go back into it
     * ([withTagsWritten]), so none is lost.
     */
    fun commitNote(id: NoteId) {
        val i = notes.indexOfFirst { it.id == id }
        if (i < 0) return
        val n = withTagsWritten(notes[i])
        val bookmark = n.type == NoteType.Bookmark && BookmarkMarkdown.read(n.body) != null
        val writtenBody = n.writtenText
        val writtenTitle = if (bookmark && hasAutoTitle(n)) "" else n.title
        val tags = writtenTags(n.tags, writtenTitle, writtenBody)
        val token = noteProjectToken(writtenTitle + "\n" + writtenBody)
        val project = token?.let { resolveProject(n.space, it) }
        // a space with no room for it: "&name" stays in the text, so what was written isn't lost and can be tried again
        val strip: (String) -> String = if (token != null && project == null) { it -> it } else ::stripProjects
        val title = if (bookmark && writtenTitle.isEmpty()) n.title else strip(n.title).ifBlank { n.title.trim() }
        val body = if (bookmark) BookmarkMarkdown.withNotes(n.body, strip(writtenBody)) else strip(n.body)
        notes[i] = fit(n.copy(title = title, body = body, tags = tags, projectId = project?.id ?: n.projectId))
        saveNotes()
    }

    fun note(id: NoteId?): Note? = id?.let { nid -> notes.firstOrNull { it.id == nid } }

    /** The note a task belongs to, if it still exists. */
    fun noteForTask(taskId: TaskId): Note? = note(tasks.firstOrNull { it.id == taskId }?.noteId)

    fun tasksForNote(noteId: NoteId): List<Task> = tasks.filter { it.noteId == noteId }

    /** Attaches a task to a note, or detaches it with null. */
    fun attachTask(taskId: TaskId, noteId: NoteId?) {
        val i = tasks.indexOfFirst { it.id == taskId }
        if (i < 0 || note(noteId)?.isTemplate == true) return
        tasks[i] = tasks[i].copy(noteId = noteId)
        saveTasks()
    }

    /**
     * Ticks a to-do in a note's text; to-dos and tasks are independent. A task's block ticks its task; one whose task
     * isn't here any more becomes the to-do it reads as, ticked.
     */
    fun toggleTodo(noteId: NoteId, line: Int) {
        val n = note(noteId) ?: return
        val ref = n.body.split('\n').getOrNull(line)?.let { taskRefOf(it, line) }
        if (ref != null) {
            if (task(ref.id) != null) toggleTask(ref.id) else updateNote(n.copy(body = withRefUnlinked(n.body, ref.id, done = true)))
            return
        }
        // in a list note, a ticked item goes to the bottom; in a note, in a list that keeps them there (done-last)
        val body = if (n.type == NoteType.List) sinkDone(toggleTodoLine(n.body, line)) else tickedTodo(n.body, line)
        updateNote(n.copy(body = body))
    }

    /** Saves a change to a note; a title taken from its text, left as it was, is taken from the new text ([titleFollowingText]). */
    fun updateNote(note: Note) {
        notes.changeFirst({ it.id == note.id }) { old -> updatedNote(old, note) { project(it)?.space } }
        saveNotes()
    }

    /** Puts a note (or a list) in the archive, or back in Notes with false; the rest stays as it is, its pin too. */
    fun archiveNote(id: NoteId, archived: Boolean = true) = archiveNotes(listOf(id), archived)

    /** [archiveNote] for several at once, saved together. */
    fun archiveNotes(ids: Collection<NoteId>, archived: Boolean = true) {
        val wanted = ids.toSet()
        var changed = false
        notes.forEachIndexed { i, n ->
            if (n.id in wanted && !n.isTemplate && n.archived != archived) {
                notes[i] = n.copy(archived = archived)
                changed = true
            }
        }
        if (changed) saveNotes()
    }

    /** Pins notes at the top of Notes, or unpins them, saved together; templates aren't pinned. */
    fun pinNotes(ids: Collection<NoteId>, pinned: Boolean = true) {
        val wanted = ids.toSet()
        var changed = false
        notes.forEachIndexed { i, n ->
            if (n.id in wanted && !n.isTemplate && n.pinned != pinned) {
                notes[i] = n.copy(pinned = pinned)
                changed = true
            }
        }
        if (changed) saveNotes()
    }

    /** Deletes a note (into the trash); its tasks stay, without the link. */
    fun deleteNote(id: NoteId): Long? = deleteNotes(listOf(id)).firstOrNull()

    /**
     * Notes as Pallino Cloud has them, in one save: each one here takes the account's, in its place; a new one goes at
     * the top, as one just made does. The app's rules hold (a project only of the note's space, three tags at most).
     */
    fun takeNotes(taken: List<Note>) {
        if (taken.isEmpty()) return
        val index = notes.withIndex().associate { (i, n) -> n.id to i }
        val fresh = mutableListOf<Note>()
        taken.forEach { n ->
            val fitted = fit(n)
            val i = index[n.id]
            if (i != null) notes[i] = fitted else fresh += fitted
        }
        notes.addAll(0, fresh)
        saveNotes()
    }

    /**
     * Gives note [old] the id [new], with the tasks that point to it: for a note whose id the account can't take (not a
     * UUID, or another account's). False when there is no [old] or [new] is taken.
     */
    fun changeNoteId(old: NoteId, new: NoteId): Boolean {
        val i = notes.indexOfFirst { it.id == old }
        if (i < 0 || notes.any { it.id == new }) return false
        notes[i] = notes[i].copy(id = new)
        val linked = tasks.any { it.noteId == old }
        tasks.forEachIndexed { j, t -> if (t.noteId == old) tasks[j] = t.copy(noteId = new) }
        saveNotes()
        if (linked) saveTasks()
        return true
    }

    /**
     * [deleteNote] for several at once, saved together (saving the trash encodes all of it): each note has an entry
     * of its own, to come back alone. Returns the entries, in the order they were made.
     */
    fun deleteNotes(ids: Collection<NoteId>): List<Long> {
        val linked = tasks.any { it.noteId in ids }
        val entries = ids.mapNotNull(::moveNoteToTrash)
        if (entries.isNotEmpty()) {
            saveTrash()
            saveNotes()
        }
        if (linked) saveTasks()
        return entries
    }

    private fun moveNoteToTrash(id: NoteId): Long? {
        val i = notes.indexOfFirst { it.id == id }
        if (i < 0) return null
        val n = notes[i]
        val relinks = tasks.filter { it.noteId == id }.map { Relink(LinkField.Note, id.value, null, taskId = it.id) }
        val what = if (n.isTemplate) "Template" else "Note"
        val entry = intoTrash(Trashed("$what “${n.title.ifBlank { "Untitled" }}”", notes = listOf(n), noteIndex = i, relinks = relinks))
        notes.removeAt(i)
        tasks.forEachIndexed { i, t -> if (t.noteId == id) tasks[i] = t.copy(noteId = null) }
        return entry
    }

    /**
     * Saves a change to a task. Its subtasks in its space that were in its project follow it to the new one. Moved to a
     * later day or time, a task started by hand is to do again, unless the same change starts it.
     */
    fun updateTask(task: Task) {
        val i = tasks.indexOfFirst { it.id == task.id }
        if (i >= 0) {
            val before = tasks[i]
            val dated = if (task.day != before.day && task.recurrence == before.recurrence)
                task.copy(recurrence = task.recurrence?.copy(anchorDay = null)) else task
            val edited = if (dated.started && before.started && movedLater(before, dated)) dated.copy(started = false) else dated
            val now = fit(knowWho(edited))
            tasks[i] = now
            // renamed: its blocks in the notes say it too
            if (now.title != before.title) retitleTaskBlocks(now.id, now.title)
            if (now.projectId != before.projectId) {
                tasks.forEachIndexed { j, c ->
                    if (c.parentId == now.id && c.space == now.space && c.projectId == before.projectId) tasks[j] = c.copy(projectId = now.projectId)
                }
            }
        }
        saveTasks()
    }

    /** Whether [after] is planned later than [before]: a later day, or the same day at a later time (or newly dated). */
    private fun movedLater(before: Task, after: Task): Boolean {
        val day = after.day ?: return false
        val was = before.day ?: return true
        if (day != was) return day.isAfter(was)
        val t = timeOf(after.time) ?: return false
        return timeOf(before.time)?.let(t::isAfter) ?: true
    }

    /** Starts a task by hand, or with false puts it back to do; nothing for one that is done. */
    fun setStarted(id: TaskId, started: Boolean) {
        val i = tasks.indexOfFirst { it.id == id }
        if (i < 0 || tasks[i].done || tasks[i].started == started) return
        tasks[i] = tasks[i].copy(started = started)
        saveTasks()
    }

    /**
     * Tasks as Pallino Cloud has them, in one save: each one here takes the account's, in its place; a new one goes at
     * the top, as one just made does. The app's rules hold (a project only of the task's space, three tags at most), and
     * a name it is assigned to is one of its space's people.
     */
    fun takeTasks(taken: List<Task>) {
        if (taken.isEmpty()) return
        val index = tasks.withIndex().associate { (i, t) -> t.id to i }
        val fresh = mutableListOf<Task>()
        taken.forEach { t ->
            val fitted = fit(t)
            val i = index[t.id]
            if (i != null) tasks[i] = fitted else fresh += fitted
        }
        tasks.addAll(0, fresh)
        knowPeopleOf(taken)
        saveTasks()
    }

    /**
     * The names [taken] are assigned to, as people of their spaces when they aren't yet (tasks the sync wrote a row at a
     * time, or took): saved only when one was added.
     */
    fun knowPeopleOf(taken: Collection<Task>) =
        knowPeople(taken.filter { it.who.isNotEmpty() && it.who != ME }.groupBy({ it.space }, { it.who }))

    /**
     * [names] as people of their spaces, those that aren't yet (the members of a shared space, the names of tasks that
     * came from Pallino Cloud): saved only when one was added.
     */
    fun knowPeople(names: Map<SpaceId, Collection<String>>) {
        val before = spaces.toList()
        names.forEach { (space, those) ->
            val i = spaceIndex(space).takeIf { it >= 0 } ?: return@forEach
            those.map(::tidyName).filter { it.isNotEmpty() && !it.equals(ME, true) }.forEach { name ->
                val s = spaces[i]
                if (s.people.none { personKey(it.name) == personKey(name) }) spaces[i] = s.copy(people = s.people + Person(name))
            }
        }
        if (spaces != before) saveSpaces()
    }

    /**
     * Gives task [old] the id [new], with its subtasks: for a task whose id the account can't take (not a UUID, or
     * another account's). False when there is no [old] or [new] is taken.
     */
    fun changeTaskId(old: TaskId, new: TaskId): Boolean {
        val i = tasks.indexOfFirst { it.id == old }
        if (i < 0 || tasks.any { it.id == new }) return false
        tasks[i] = tasks[i].copy(id = new)
        tasks.forEachIndexed { j, t -> if (t.parentId == old) tasks[j] = t.copy(parentId = new) }
        saveTasks()
        return true
    }

    /**
     * Tasks deleted elsewhere (on the Pallino Cloud account), saved together: each into the trash with an entry of its
     * own. Its subtasks stay, as [deleteTask] leaves them: the link to it is emptied as the transaction ends, as the
     * account did on its side, so they aren't changes of this phone to send. Returns the entries.
     */
    fun trashTasks(ids: Collection<TaskId>): List<Long> {
        val entries = ids.mapNotNull { id ->
            val i = tasks.indexOfFirst { it.id == id }
            if (i < 0) return@mapNotNull null
            val t = tasks[i]
            intoTrash(Trashed("Task “${t.title}”", tasks = listOf(t), taskIndex = i)).also { tasks.removeAt(i); unlinkTaskBlocks(listOf(t)) }
        }
        if (entries.isEmpty()) return entries
        saveTrash()
        saveTasks()
        return entries
    }

    /** Deletes one task into the trash (subtasks it has stay as they are); [restore] with what it returns puts it back. */
    fun deleteTask(id: TaskId): Long? {
        val i = tasks.indexOfFirst { it.id == id }
        if (i < 0) return null
        val t = tasks[i]
        val entry = toTrash(Trashed("Task “${t.title}”", tasks = listOf(t), taskIndex = i))
        tasks.removeAt(i)
        unlinkTaskBlocks(listOf(t))
        saveTasks()
        return entry
    }

    fun toggleTask(id: TaskId) {
        val t = task(id) ?: return
        if (!t.done) setDone(id) else updateTask(t.copy(done = false))
    }

    /** Completes this occurrence; a habit stays open with the same id and its next date. */
    fun setDone(id: TaskId) {
        if (completeOccurrence(id)) saveTasks()
    }

    /** Mutates one occurrence in memory; tree completion persists the whole change together. */
    private fun completeOccurrence(id: TaskId): Boolean {
        val t = task(id) ?: return false
        if (t.done) return false
        val i = tasks.indexOfFirst { it.id == id }
        val r = t.recurrence
        if (r == null) {
            tasks[i] = t.copy(done = true, started = false)
        } else {
            val today = currentDay()
            val scheduled = t.day ?: today
            val next = r.next(scheduled, today)
            tasks[i] = t.copy(
                day = next, done = false, started = false,
                habit = t.habit.completed(r, scheduled, today),
                // Absolute reminders belong to this occurrence; relative ones follow the next date.
                reminders = t.reminders.filterIsInstance<Reminder.Before>(),
            )
            // Non-recurring subtasks start again with their parent; independent habits keep their own cadence.
            val shift = ChronoUnit.DAYS.between(scheduled, next)
            tasks.forEachIndexed { j, child ->
                if (child.parentId == id && child.recurrence == null) tasks[j] = child.copy(
                    done = false, started = false, day = child.day?.plusDays(shift),
                    reminders = child.reminders.filterIsInstance<Reminder.Before>(),
                )
            }
        }
        return true
    }

    /** Restores a completion snapshot, including habit dates/statistics and subtasks, in one write. */
    fun restoreTasks(before: List<Task>) {
        before.forEach { t -> tasks.changeFirst({ it.id == t.id }) { fit(t) } }
        saveTasks()
    }

    /**
     * Moves a task to tomorrow: the day after its own, or after today when it was overdue or had no date. Snoozed, a
     * task started by hand is to do again.
     */
    fun moveToTomorrow(id: TaskId) {
        val i = tasks.indexOfFirst { it.id == id }
        if (i < 0) return
        val today = currentDay()
        tasks[i] = fit(
            tasks[i].copy(
                day = maxOf(tasks[i].day ?: today, today).plusDays(1), recurrence = tasks[i].recurrence?.copy(anchorDay = null),
                started = false,
            ),
        )
        saveTasks()
    }

    /** Adds a reminder at [at] to a task ("In 1 h" on a notification). */
    fun remindAgain(id: TaskId, at: LocalDateTime) {
        if (tasks.changeFirst({ it.id == id }) { it.copy(reminders = it.reminders + Reminder.At(at)) }) saveTasks()
    }

    /**
     * Takes off the reminders set at a moment that has come: they have gone off. Ones before the task stay, and so do
     * those of someone else's task: they go off on their phone, which may not have shown them yet.
     */
    fun dropPastReminders(now: LocalDateTime) {
        var changed = false
        tasks.forEachIndexed { i, t ->
            if (!t.isYours) return@forEachIndexed
            val left = t.reminders.filterNot { it is Reminder.At && !it.time.isAfter(now) }
            if (left.size != t.reminders.size) {
                tasks[i] = t.copy(reminders = left)
                changed = true
            }
        }
        if (changed) saveTasks()
    }

    // ---------------------------------------------------------------- subtasks

    fun task(id: TaskId?): Task? = id?.let { tid -> tasks.firstOrNull { it.id == tid } }

    /** Direct subtasks, in list order. */
    fun children(id: TaskId): List<Task> = tasks.filter { it.parentId == id }

    /** Every task below [id], at any depth (safe against loops in the data). */
    fun descendants(id: TaskId): List<Task> {
        val out = mutableListOf<Task>()
        val seen = mutableSetOf(id)
        var level = children(id)
        while (level.isNotEmpty()) {
            val fresh = level.filter { seen.add(it.id) }
            out += fresh
            level = fresh.flatMap { children(it.id) }
        }
        return out
    }

    /** (done, total) over all the subtasks below [id]. */
    fun progress(id: TaskId): Pair<Int, Int> = descendants(id).let { d -> d.count { it.done } to d.size }

    /** The parents of [id], top-level first. */
    fun ancestors(id: TaskId): List<Task> {
        val out = mutableListOf<Task>()
        val seen = mutableSetOf(id)
        var p = task(task(id)?.parentId)
        while (p != null && seen.add(p.id)) {
            out.add(0, p)
            p = task(p.parentId)
        }
        return out
    }

    /** Whether [id] can take subtasks: only top-level tasks can ([MAX_TASK_LEVELS]). */
    fun canHaveSubtasks(id: TaskId): Boolean = task(id)?.parentId == null

    /** Tasks that [childId] could be put under: top-level, in its space, not itself. Empty if it has subtasks. */
    fun parentCandidates(childId: TaskId): List<Task> {
        val child = task(childId) ?: return emptyList()
        if (children(childId).isNotEmpty()) return emptyList()
        return tasks.filter { it.id != childId && it.parentId == null && it.space == child.space && !it.done }
    }

    /** Tasks that could become subtasks of [parentId]: top-level, without subtasks, in its space. */
    fun subtaskCandidates(parentId: TaskId): List<Task> {
        val parent = task(parentId) ?: return emptyList()
        if (parent.parentId != null) return emptyList()
        val withChildren = tasks.mapNotNull { it.parentId }.toSet()
        return tasks.filter { it.id != parentId && it.parentId == null && it.id !in withChildren && it.space == parent.space && !it.done }
    }

    /**
     * Puts task [childId] under [parentId], or makes it top-level again with null. Subtasks are made by
     * association: a task is written as usual, then attached. It takes the parent's tags on top of its own, and the
     * parent's project (its own stays when the parent has none). Returns false when that would break the two levels.
     */
    fun setParent(childId: TaskId, parentId: TaskId?): Boolean {
        val i = tasks.indexOfFirst { it.id == childId }
        if (i < 0) return false
        val child = tasks[i]
        if (parentId == null) {
            tasks[i] = child.copy(parentId = null)
            saveTasks()
            return true
        }
        val parent = task(parentId) ?: return false
        if (parentId == childId || parent.parentId != null || children(childId).isNotEmpty()) return false
        tasks[i] = child.copy(
            parentId = parentId, projectId = parent.projectId?.takeIf { parent.space == child.space } ?: child.projectId,
            tags = capTags(parent.tags + child.tags),
        )
        saveTasks()
        return true
    }

    /**
     * Adds [sub] under [parentId], which must be a top-level task. It inherits the parent's tags (on top of
     * its own); space and project start as the parent's, and can be changed later.
     */
    /**
     * Creates the tasks "Extract tasks" proposed ([proposed]) that were [picked] (their indices), in the note's
     * project: one under another becomes its subtask when that one is created too, otherwise a task of its own. One
     * under a task of the note that already exists goes under it, while it's still a top-level task of that note. A
     * change to a task of the note is made only if the task is still as it was when proposed.
     */
    fun addProposed(proposed: List<Proposed>, picked: List<Int>, projectId: ProjectId?, source: Note? = null): List<Task> {
        // Checked inside the same transaction as the writes, including concurrent editor changes.
        if (source != null && notes.firstOrNull { it.id == source.id } != source) return emptyList()
        if (proposed.any { it.task.title.isBlank() } || proposed.withIndex().any { (i, p) ->
            p.parent != null && (p.under != null || p.parent !in 0 until i || proposed[p.parent].isSubtask || proposed[p.parent].replaces != null) ||
                p.replaces != null && (p.isSubtask || p.task.id != p.replaces.id || p.task.noteId != p.replaces.noteId)
        }) return emptyList()
        val known = tasks.filter { it.noteId != null }.groupBy { it.noteId }
            .mapValues { (_, list) -> list.map { it.title.trim().lowercase(java.util.Locale.ROOT) }.toMutableSet() }.toMutableMap()
        val made = mutableMapOf<Int, Task>()
        picked.distinct().sorted().forEach { i ->
            val p = proposed.getOrNull(i) ?: return@forEach
            if (source != null && (p.task.noteId != source.id || p.task.space != source.space)) return@forEach
            val key = p.task.title.trim().lowercase(java.util.Locale.ROOT)
            if (p.replaces != null) {
                if (task(p.replaces.id) != p.replaces) return@forEach
                p.task.noteId?.let { known.getOrPut(it) { mutableSetOf() }.add(key) }
                updateTask(p.task.copy(title = p.task.title.trim()))
                task(p.task.id)?.let { made[i] = it }
                return@forEach
            }
            if (p.task.noteId != null && !known.getOrPut(p.task.noteId) { mutableSetOf() }.add(key)) return@forEach
            val t = p.task.copy(title = p.task.title.trim(), projectId = projectId)
            val under = p.under?.let { task(it.id) }?.takeIf { it.parentId == null && it.noteId == p.task.noteId }
            made[i] = (p.parent?.let(made::get) ?: under)?.let { addSubtask(it.id, t) } ?: addTask(t)
        }
        return made.values.toList()
    }

    fun addSubtask(parentId: TaskId, sub: Task): Task? {
        val parent = task(parentId) ?: return null
        if (parent.parentId != null) return null
        return addTask(
            sub.copy(
                parentId = parentId, space = parent.space, projectId = parent.projectId,
                tags = capTags(parent.tags + sub.tags),
            ),
        )
    }

    /** Ticks a task and everything below it. */
    fun completeTree(id: TaskId) {
        // Children first, so a recurring parent can reset them for the next occurrence.
        var changed = false
        (descendants(id).map { it.id }.reversed() + id).forEach { if (completeOccurrence(it)) changed = true }
        if (changed) saveTasks()
    }

    /** Deletes a task with all its subtasks. */
    fun deleteTree(id: TaskId): Long? {
        val t = task(id) ?: return null
        val ids = (descendants(id).map { it.id } + id).toSet()
        val gone = tasks.filter { it.id in ids }
        val n = gone.size - 1
        val entry = toTrash(
            Trashed(
                "Task “${t.title}”" + if (n > 0) " and $n " + (if (n == 1) "subtask" else "subtasks") else "",
                tasks = gone, taskIndex = tasks.indexOfFirst { it.id in ids },
            ),
        )
        tasks.removeAll { it.id in ids }
        unlinkTaskBlocks(gone)
        saveTasks()
        return entry
    }

    /** Deletes a task (into the trash) but keeps its subtasks, moving them up one level. */
    fun deleteKeepingSubtasks(id: TaskId): Long? {
        val t = task(id) ?: return null
        val relinks = tasks.filter { it.parentId == id }.map { Relink(LinkField.Parent, id.value, t.parentId?.value, taskId = it.id) }
        val entry = toTrash(Trashed("Task “${t.title}”", tasks = listOf(t), taskIndex = tasks.indexOf(t), relinks = relinks))
        tasks.forEachIndexed { i, c -> if (c.parentId == id) tasks[i] = c.copy(parentId = t.parentId) }
        tasks.removeAll { it.id == id }
        unlinkTaskBlocks(listOf(t))
        saveTasks()
        return entry
    }

    // ---------------------------------------------------------------- trash

    private fun saveTrash() = persistence?.saveTrash(trash.toList())

    /** Whether [e] has been in the trash longer than [TRASH_DAYS] days. */
    private fun expired(e: Trashed): Boolean = e.at.isBefore(LocalDateTime.now(clock).minusDays(TRASH_DAYS))

    /** Forgets what has been in the trash longer than [TRASH_DAYS] days; true if something went. */
    private fun purgeTrash(): Boolean = trash.removeAll(::expired)

    /** Puts [e] in the trash, before what it holds is removed: with when, today's date and the spaces as they are. */
    private fun toTrash(e: Trashed): Long = intoTrash(e).also { saveTrash() }

    /** [toTrash], leaving the saving to the caller. */
    private fun intoTrash(e: Trashed): Long {
        // the time it happened, and a different one for two deletions in the same millisecond
        val id = maxOf(clock.millis(), (trash.maxOfOrNull { it.id } ?: 0) + 1)
        trash.add(0, e.copy(id = id, at = LocalDateTime.now(clock), spaceNames = spaces.associate { it.id to it.name }))
        purgeTrash()
        return id
    }

    /**
     * Puts trash entry [id] back: its space at the end of the spaces (with a number if its name is taken now), its
     * projects, notes and tasks where they were, and the links that the deletion took from what stayed. Something
     * whose space has gone since goes to the space with that name, or the first one. A task whose id is in use again
     * gets a new one. False when there is no such entry.
     */
    fun restore(id: Long?): Boolean = id != null && restoreAll(listOf(id)) == 1

    /** [restore] for several entries at once, saved together, the last deleted first so each note finds its place. How many came back. */
    fun restoreAll(ids: Collection<Long>): Int {
        val entries = trash.filter { it.id in ids }.sortedByDescending { it.id }
        if (entries.isEmpty()) return 0
        entries.forEach(::putBack)
        peopleOfTasks()
        // a task put back under one that has become a subtask since
        flattenSubtasks()
        saveSpaces()
        saveProjects()
        saveNotes()
        saveTasks()
        saveTrash()
        return entries.size
    }

    private fun putBack(e: Trashed) {
        val restoredSpace = e.space?.let { s ->
            val sid = s.id.takeIf { spaceOf(it) == null } ?: SpaceId.new()
            spaces.add(s.copy(name = freeSpaceName(s.name, spaces.map { it.name }), id = sid))
            sid
        }
        fun spaceFor(old: SpaceId): SpaceId {
            if (spaceOf(old) != null) return old
            if (e.space != null && old == e.space.id && restoredSpace != null) return restoredSpace
            val name = e.spaceNames[old]
            return spaces.firstOrNull { name != null && sameSpaceName(it.name, name) }?.id ?: spaces.first().id
        }
        // a project whose name its space has given to another one since joins that one
        val projectOf = mutableMapOf<ProjectId, ProjectId>()
        e.projects.filter { p -> projects.none { it.id == p.id } }.reversed().forEach { p ->
            val space = spaceFor(p.space)
            val same = projects.firstOrNull { it.space == space && sameProjectName(it.name, p.name) }
            if (same != null) projectOf[p.id] = same.id else projects.add(e.projectIndex.coerceIn(0, projects.size), p.copy(space = space))
        }
        fun projectOf(id: ProjectId?) = id?.let { projectOf[it] ?: it }
        e.notes.filter { n -> notes.none { it.id == n.id } }.reversed().forEach { n ->
            notes.add(e.noteIndex.coerceIn(0, notes.size), fit(n.copy(space = spaceFor(n.space), projectId = projectOf(n.projectId))))
        }
        // ids: kept when free, else new ones (and the subtasks follow)
        val used = tasks.map { it.id }.toMutableSet()
        val ids = e.tasks.associate { t -> t.id to (if (t.id in used) TaskId.new() else t.id).also { used += it } }
        e.tasks.reversed().forEach { t ->
            val parent = t.parentId?.let { ids[it] ?: it }?.takeIf { it in used }
            tasks.add(
                e.taskIndex.coerceIn(0, tasks.size),
                fit(
                    t.copy(
                        id = ids.getValue(t.id), space = spaceFor(t.space), parentId = parent,
                        noteId = t.noteId?.takeIf { n -> notes.any { it.id == n } },
                        projectId = projectOf(t.projectId)?.takeIf { p -> projects.any { it.id == p } },
                    ),
                ),
            )
        }
        // the links of what stayed, if nothing has changed them since
        e.relinks.forEach { r ->
            val before = when (r.field) {
                LinkField.Parent -> (ids[TaskId(r.before)] ?: TaskId(r.before)).value
                LinkField.Project -> projectOf(ProjectId(r.before))?.value
                LinkField.Note -> r.before
            }
            r.taskId?.let { tid ->
                val i = tasks.indexOfFirst { it.id == tid }
                if (i < 0) return@let
                val t = tasks[i]
                tasks[i] = when (r.field) {
                    LinkField.Parent -> if (t.parentId?.value == r.after && before?.let(::TaskId) in used) t.copy(parentId = before?.let(::TaskId)) else t
                    LinkField.Note -> if (t.noteId?.value == r.after && notes.any { it.id.value == before }) t.copy(noteId = before?.let(::NoteId)) else t
                    LinkField.Project -> if (t.projectId?.value == r.after) fit(t.copy(projectId = before?.let(::ProjectId))) else t
                }
            }
            r.noteId?.let { nid ->
                val i = notes.indexOfFirst { it.id == nid }
                if (i >= 0 && r.field == LinkField.Project && notes[i].projectId?.value == r.after) notes[i] = fit(notes[i].copy(projectId = before?.let(::ProjectId)))
            }
        }
        trash.remove(e)
    }

    /** Deletes a trash entry for good. */
    fun forget(id: Long) {
        trash.removeAll { it.id == id }
        saveTrash()
    }

    fun emptyTrash() {
        trash.clear()
        saveTrash()
    }
}

/** Puts [change] of the first element [match] finds in its place; false when there is none. */
internal inline fun <T> MutableList<T>.changeFirst(match: (T) -> Boolean, change: (T) -> T): Boolean {
    val i = indexOfFirst(match)
    if (i < 0) return false
    this[i] = change(this[i])
    return true
}

/** The filters of a tab of Notes as a setting: as a filter is kept ([SavedNoteFilters]), the project left out. */
private fun encodeTabFilters(f: NoteFilters): String = SavedNoteFilters.encodeFilters(f).toString()

/** What [encodeTabFilters] wrote; empty or unreadable is none. */
private fun decodeTabFilters(text: String?): NoteFilters? =
    text?.takeIf { it.isNotBlank() }?.let { runCatching { SavedNoteFilters.decodeFilters(JSONObject(it)) }.getOrNull() }

/** In AiStep's order, so the same choice is always saved the same way. */
private fun encodeAiSteps(steps: Set<AiStep>) = AiStep.entries.filter { it in steps }.joinToString(",") { it.name }
