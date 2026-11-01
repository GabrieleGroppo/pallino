package com.gabriele.pallino.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.gabriele.pallino.logic.DayFilter
import com.gabriele.pallino.logic.FocusContext
import com.gabriele.pallino.logic.NO_PRIORITY
import com.gabriele.pallino.logic.NoteFilters
import com.gabriele.pallino.logic.NoteKind
import com.gabriele.pallino.logic.NotePin
import com.gabriele.pallino.logic.NoteContent
import com.gabriele.pallino.logic.TaskFilters
import com.gabriele.pallino.logic.noteProjectToken
import com.gabriele.pallino.logic.noteTags
import com.gabriele.pallino.logic.projectKey
import com.gabriele.pallino.logic.projectNameFrom
import com.gabriele.pallino.logic.stripProjects
import com.gabriele.pallino.logic.spaceGuide
import com.gabriele.pallino.logic.stripTags
import com.gabriele.pallino.logic.toggleTodoLine
import com.gabriele.pallino.logic.sinkDone
import com.gabriele.pallino.logic.Proposed
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import org.json.JSONArray

/** The dark theme's page, which the spaces' dark tones are mixed with (declared before [Palettes], which uses it). */
private val DarkSurface = Color(0xFF131317)

/**
 * The tones a space is drawn with. [main] is the same in both themes; the dark theme's tones are mixed from it
 * and the dark page ([Ink.Surface]), and stay at 6.5:1 or more for text (checked for every palette).
 */
data class Palette(val main: Color, val container: Color, val bg: Color, val dark: Color) {
    val darkContainer = lerp(DarkSurface, main, 0.30f)
    val darkBg = lerp(DarkSurface, main, 0.14f)
    val darkInk = lerp(main, Color.White, 0.55f)
}

val Palettes = listOf(
    Palette(Color(0xFF2F5FD0), Color(0xFFDCE6FB), Color(0xFFF4F7FE), Color(0xFF14307A)), // blue
    Palette(Color(0xFFB25400), Color(0xFFFDE5CF), Color(0xFFFFF8F2), Color(0xFF5E2C00)), // orange
    Palette(Color(0xFFB3135F), Color(0xFFFADCEA), Color(0xFFFEF6FA), Color(0xFF670A37)), // magenta
    Palette(Color(0xFF1B7F3B), Color(0xFFD5F0DC), Color(0xFFF3FBF5), Color(0xFF0B4220)), // green
    Palette(Color(0xFF6A3FC8), Color(0xFFE6DDFA), Color(0xFFF8F5FE), Color(0xFF341A73)), // purple
    Palette(Color(0xFF00787A), Color(0xFFCDEFEF), Color(0xFFF1FAFA), Color(0xFF003F40)), // teal
    Palette(Color(0xFFC62828), Color(0xFFFADBD8), Color(0xFFFEF5F4), Color(0xFF6B1010)), // red
    Palette(Color(0xFF505866), Color(0xFFE2E5EA), Color(0xFFF6F7F9), Color(0xFF262B33)), // slate
)

/**
 * A space (University, Personal…). Spaces are referred to by their position in [Spaces].
 * [prompt] tells the AI what matters in this space; Focus ranks with it.
 */
/** A space; [people] are the ones tasks here can be assigned to (added in the space's settings, or with @name). */
data class Space(val name: String, val palette: Int = 0, val prompt: String = "", val people: List<Person> = emptyList()) {
    private val tones get() = Palettes[palette.coerceIn(0, Palettes.lastIndex)]
    /** The space's colour: headers, dots, filled buttons (with white on them). */
    val main get() = tones.main
    /** A tint for chips, cards and the chosen tab: pale on the light page, deep on the dark one. */
    val container get() = if (Appearance.dark) tones.darkContainer else tones.container
    /** A fainter tint, for large areas. */
    val bg get() = if (Appearance.dark) tones.darkBg else tones.bg
    /** Text and icons in the space's colour on [container], [bg] or the page. */
    val ink get() = if (Appearance.dark) tones.darkInk else tones.dark
    /** A deep shade, for text on a white pill drawn over [main]: the same in both themes, like the pill. */
    val dark get() = tones.dark
    /** The pale tint in both themes, for what is drawn on a header (which doesn't change with the theme). */
    val pale get() = tones.container
}

/** Two space names are the same one when they differ only in case or in the spaces around them. */
fun sameSpaceName(a: String, b: String) = a.trim().equals(b.trim(), ignoreCase = true)

/** [name] if none of [taken] is the same name, else "[name] 2", "[name] 3"… whichever is free first. */
fun freeSpaceName(name: String, taken: List<String>): String {
    val base = name.trim()
    if (taken.none { sameSpaceName(it, base) }) return base
    return generateSequence(2) { it + 1 }.map { "$base $it" }.first { n -> taken.none { sameSpaceName(it, n) } }
}

/** A new start (no sample data, or after Erase data): only Personal; other spaces are made in Profile. */
fun defaultSpaces() = listOf(Space("Personal", 1))

/** The three fixed spaces before spaces could be made (before 0.10): data from then counts on them by position. */
fun legacySpaces() = listOf(Space("University", 0), Space("Personal", 1), Space("Rotaract", 2))

/**
 * The spaces, shared by the whole UI and kept in step with the database by [AppStore]. They are only
 * added at the end or removed through [AppStore.deleteSpace], which renumbers what comes after.
 */
val Spaces = mutableStateListOf<Space>().apply { addAll(defaultSpaces()) }

/** A place the user goes often ("Home", "Main library"). Tasks name it with "at …". [id] is a UUID. */
data class Place(val id: String, val name: String)

/** A project inside a space (no subprojects). Tasks and notes can belong to one. [id] is a UUID. */
data class Project(val id: String, val space: Int, val name: String)

/**
 * Two project names are the same project when they differ only in case, spaces or punctuation, as "&" reads them
 * ([projectKey]: "Charity dinner", "charity-dinner"). A name of only symbols is compared as written.
 */
fun sameProjectName(a: String, b: String): Boolean {
    val ka = projectKey(a)
    val kb = projectKey(b)
    return if (ka.isEmpty() || kb.isEmpty()) a.trim().equals(b.trim(), ignoreCase = true) else ka == kb
}

/** Light, dark, or whatever the phone uses. */
enum class ThemeMode { System, Light, Dark }

/** What swiping a task in the list does, chosen for each direction in Profile. */
enum class SwipeAction(val label: String) {
    Off("Off"),
    Complete("Complete"),
    Snooze("Snooze a day"),
    RemindLater("Remind in 1 h"),
    Day("Pick a day"),
    Deadline("Deadline"),
}

/**
 * How the app looks. [Ink] and the spaces' tones read it, so every screen follows a change at once.
 * [theme] is the user's choice (saved by [AppStore.theme]); [systemDark] comes from the phone (MainActivity).
 */
object Appearance {
    var theme by mutableStateOf(ThemeMode.System)
    var systemDark by mutableStateOf(false)
    /** Low colour: headers become neutral, and a space's colour is kept for its name, dots and main buttons. */
    var lowColour by mutableStateOf(false)
    val dark: Boolean
        get() = when (theme) {
            ThemeMode.System -> systemDark
            ThemeMode.Light -> false
            ThemeMode.Dark -> true
        }
}

/**
 * The neutral colours, in the light theme or the dark one. What is drawn on a space colour (white text, white
 * pills, the dark Focus and Profile headers) looks the same in both themes and doesn't come from here.
 */
object Ink {
    private val dark get() = Appearance.dark

    /** The page: lists, sheets, the bar at the bottom. */
    val Surface get() = if (dark) DarkSurface else Color.White
    /** What floats over the page: sheets, menus, cards on Search, the search field (lighter than the page in the dark). */
    val Elevated get() = if (dark) Color(0xFF1E1E24) else Color.White
    val Text get() = if (dark) Color(0xFFEDEDF2) else Color(0xFF1B1B21)
    val Muted get() = if (dark) Color(0xFFB4B4C0) else Color(0xFF4A4A55)
    val Faint get() = if (dark) Color(0xFF8E8E9B) else Color(0xFF6B6B76)
    val Line get() = if (dark) Color(0xFF2C2C34) else Color(0xFFECECF1)
    val Chip get() = if (dark) Color(0xFF25252C) else Color(0xFFF1F1F5)
    /** The outline of options that aren't chosen (3:1 on the page). */
    val Outline get() = if (dark) Color(0xFF6E6E7A) else Color(0xFF8A8A96)
    /** Sheet handles and light borders. */
    val Handle get() = if (dark) Color(0xFF4A4A55) else Color(0xFFC9C9D1)
    /** The header of Focus, Profile and "all spaces", with white on it: the same in both themes. */
    val Neutral = Color(0xFF2A2A33)
    /** The chosen tab and neutral chips on the page. */
    val NeutralContainer get() = if (dark) Color(0xFF34343D) else Color(0xFFE6E6EC)
    /** Neutral controls on the page (a switch that is on, a chosen option): dark on light, light on dark… */
    val Accent get() = if (dark) Color(0xFFE2E2E8) else Neutral
    /** …and what is written on them. */
    val OnAccent get() = if (dark) Color(0xFF1B1B21) else Color.White
    /** The grey behind cards and sheets: Search, and the headers in low colour. */
    val Backdrop get() = if (dark) Color(0xFF0D0D10) else Color(0xFFF6F6F9)
    val Toast get() = if (dark) Color(0xFF3A3A44) else Color(0xFF141418)
    val Danger get() = if (dark) Color(0xFFFF8A80) else Color(0xFFB3261E)
}

/**
 * Pallino's own colours, apart from the spaces': the logo (a white dot on beige, like the app icon) and the
 * welcome screen. Kept in one place so that the dot and the icon can later become the user's choice.
 * The icon's background is `@color/brand` in the resources: keep it equal to [Beige].
 */
object Brand {
    /** Light brown, beige: around the dot, and the colour of the app. */
    val Beige = Color(0xFFCBAE8B)
    /** The dot. */
    val Dot = Color.White
    /** Dark brown, for text and buttons on [Beige] (7.5:1). */
    val Brown = Color(0xFF2E2014)
}

data class Task(
    val id: Int,
    val space: Int,
    val title: String,
    val desc: String = "",
    /** Days from today (the store's, see [AppStore.keepDates]), or null when the task has no date (it sits in the Inbox). */
    val day: Int? = null,
    val time: String = "",
    /** Days from today, like [day], or null when there is no deadline. */
    val deadline: Int? = null,
    /** The deadline's time, written like [time] ("5:00 PM"); empty for any time that day. */
    val deadlineTime: String = "",
    /** 1 (urgent) to 4 (none). */
    val prio: Int = 4,
    val tags: List<String> = emptyList(),
    /** Initial of the assignee; "G" is the user. */
    val who: String = "",
    val location: String = "",
    val done: Boolean = false,
    /** The note this task belongs to. The link goes one way: the note's text knows nothing about it. */
    val noteId: String? = null,
    /** The task this is a subtask of. Two levels only: a subtask has no subtasks ([MAX_TASK_LEVELS]). */
    val parentId: Int? = null,
    /** The project in its space, if any. */
    val projectId: String? = null,
    /** Reminders set for this task (";…" when it was written); the one at its time comes from the settings. */
    val reminders: List<Reminder> = emptyList(),
    val recurrence: Recurrence? = null,
    val habit: HabitProgress = HabitProgress(),
)

/** A task and its subtasks; subtasks can't have their own. */
const val MAX_TASK_LEVELS = 2

/** Tags of a task, note or list: three at most. */
const val MAX_TAGS = 3

/** [tags] without repeats (whatever the case), the first [MAX_TAGS] of them: the ones written later are left out. */
fun capTags(tags: List<String>): List<String> = tags.distinctBy { it.lowercase() }.take(MAX_TAGS)

/** A note: a title, a Markdown body and its tags (kept apart from the text). [id] is a UUID. */
data class Note(
    val id: String,
    val space: Int,
    val title: String,
    val body: String,
    val pinned: Boolean = false,
    val tags: List<String> = emptyList(),
    val projectId: String? = null,
    val type: NoteType = NoteType.Note,
    /** In the archive: out of Notes (and of the lists that pick a note), still searched. A pinned one stays pinned for when it comes back. */
    val archived: Boolean = false,
) {
    /** A reusable Markdown note, listed in Templates rather than Notes or the archive. */
    val isTemplate: Boolean get() = type == NoteType.Template
}

/**
 * What a note is, saved with it ("type" in the database, the backup and the .pallino front matter): text, or a
 * list, or a reusable Markdown template. A list's body is Markdown too (one "- " or "- [ ] " per item), edited one item per row.
 */
enum class NoteType {
    Note, List, Template;

    /** As written in the database and in files: "note", "list", "template". */
    val key: String get() = name.lowercase()

    companion object {
        /** The type written as [key]; anything else (or nothing, as in older files) is a plain note. */
        fun of(key: String?): NoteType = entries.firstOrNull { it.key == key?.trim()?.lowercase() } ?: Note
    }
}

/** A note read back from an exported Markdown file. */
data class ImportedNote(
    val title: String,
    val tags: List<String>,
    val tasks: List<String>,
    val body: String,
    val project: String? = null,
    val type: NoteType = NoteType.Note,
)

/** A person of a space: tasks are assigned to them by [name]; [role] is what they do there ("Prefetto"), if anything. */
data class Person(val name: String, val role: String = "")

/** A person taken out of a space ([AppStore.removePerson]): where they were, and the tasks that were theirs. */
data class RemovedPerson(val space: Int, val person: Person, val at: Int, val taskIds: List<Int>)

/** A recorded meeting waiting for the remote AI to pull out its tasks and minutes. */
data class MeetingJob(
    val id: String,
    val space: Int,
    /** How many lines of the (sample) transcript were recorded. */
    val heard: Int,
    val pullTasks: Boolean,
    val writeMinutes: Boolean,
    val ready: Boolean = false,
)

/** [Task.who] for a task assigned to you; otherwise it is a person's name, or empty for nobody. */
const val ME = "me"

/** Who a task is for, to show: "you", or the person's name. */
fun whoLabel(who: String): String = if (who == ME) "you" else who

/** A person's initials for a small badge: "Luca" → "L", "Anna Maria" → "AM". */
fun personInitials(name: String): String =
    name.split(Regex("\\s+")).filter { it.isNotEmpty() }.take(2).joinToString("") { it.take(1).uppercase() }

/** How a name is compared: "@annamaria" finds "Anna Maria", "@luca" finds "Luca". */
fun personKey(name: String): String = name.lowercase().filter { it.isLetterOrDigit() }

/**
 * Until database v11 a task kept a code for who it was for: "G" for you, "L" and "M" for the two people the app
 * had built in. They read back as you and as their names; any other value is a name already.
 */
fun legacyWho(code: String): String = when (code) {
    "G" -> ME
    "L" -> "Luca"
    "M" -> "Marta"
    else -> code
}

private val dayFormat = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)

fun dateLabel(offset: Int): String = LocalDate.now().plusDays(offset.toLong()).format(dayFormat)

fun dayLabel(offset: Int?): String = when {
    offset == null -> "No date"
    offset < 0 -> "Overdue"
    offset == 0 -> "Today"
    offset == 1 -> "Tomorrow"
    else -> dateLabel(offset)
}

/** When a task is due, as one line ("Today, 5:30 PM", "Fri 30 Oct"), or null when it has no date or time. */
fun whenLabel(t: Task): String? = when {
    t.day == null -> t.time.ifEmpty { null }
    else -> dayLabel(t.day) + if (t.time.isNotEmpty()) ", ${t.time}" else ""
}

/** A task's deadline, as one line ("Fri 30 Oct", "Fri 30 Oct, 5:00 PM"), or null when it has none. */
fun deadlineLabel(t: Task): String? =
    t.deadline?.let { dateLabel(it) + if (t.deadlineTime.isNotEmpty()) ", ${t.deadlineTime}" else "" }

/** Where the store keeps its data between launches (SQLite on the phone, nothing in previews). */
interface Persistence {
    /** null until something has been saved, so first launch knows it is a new start (Personal alone). */
    fun loadTasks(): List<Task>?
    fun loadNotes(): List<Note>?
    fun saveTasks(tasks: List<Task>)
    fun saveNotes(notes: List<Note>)
    fun getSetting(key: String): String?
    fun setSetting(key: String, value: String)
    /** Every saved preference, for backups. */
    fun allSettings(): Map<String, String>
    /** Forgets every preference (and the user), for "Erase data". */
    fun clearSettings()
    fun loadSpaces(): List<Space>?
    fun saveSpaces(spaces: List<Space>)
    fun loadProjects(): List<Project>?
    fun saveProjects(projects: List<Project>)
    fun loadPlaces(): List<Place>?
    fun savePlaces(places: List<Place>)
    /** What has been deleted in the last [TRASH_DAYS] days, newest first. */
    fun loadTrash(): List<Trashed> = emptyList()
    fun saveTrash(trash: List<Trashed>) {
        // nothing to keep it in: the trash lives in memory only
    }
}

fun newNoteId(): String = UUID.randomUUID().toString()

/**
 * The app's state. Lists live in memory for Compose; every change is written through [persistence]
 * (SQLite on the phone), so tasks and notes survive closing the app.
 */
class AppStore(private val persistence: Persistence? = null) {
    val tasks = mutableStateListOf<Task>()
    val notes = mutableStateListOf<Note>()
    val projects = mutableStateListOf<Project>()
    /** Known locations, for "at …" in tasks. */
    val places = mutableStateListOf<Place>()

    /** Meetings sent to the remote AI (simulated in the prototype); kept in memory only. */
    val meetingJobs = mutableStateListOf<MeetingJob>()

    /** The day [Task.day] and [Task.deadline] count from: the day the tasks were loaded (see [keepDates]). */
    var today: LocalDate = LocalDate.now()
        private set

    /** Called after tasks or reminder settings change, so the next alarm can be set (the app wires it up). */
    var onRemindersChanged: () -> Unit = {}

    private var spaceState by mutableIntStateOf(0)
    private var keyboardBarState by mutableStateOf(true)
    private var firstNameState by mutableStateOf("")
    private var lastNameState by mutableStateOf("")
    private var showAddTilesState by mutableStateOf(true)
    private var cloudState by mutableStateOf(false)
    private var meetingTasksState by mutableStateOf(true)
    private var meetingMinutesState by mutableStateOf(true)
    private var reminderLeadState by mutableStateOf<Int?>(0)
    private var summaryAtState by mutableStateOf<LocalTime?>(null)
    private var eveningAtState by mutableStateOf<LocalTime?>(null)
    private var swipeRightState by mutableStateOf(SwipeAction.Complete)
    private var autoBackupState by mutableStateOf(true)
    private var speechLanguageState by mutableStateOf("")
    private var swipeLeftState by mutableStateOf(SwipeAction.Snooze)
    private var spaceOpeningState by mutableStateOf(SpaceOpeningPreferences())
    private var applyingOpening = false
    private var recentSearchesState by mutableStateOf<List<String>>(emptyList())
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

    private var navigationState by mutableStateOf(NavigationPreferences())
    private var sharedSpaceNavigationState by mutableStateOf(false)
    private var notesSpaceState by mutableIntStateOf(-1)
    private var noteFiltersState by mutableStateOf(NoteFilters())
    private var tasksSpaceState by mutableIntStateOf(-1)
    private var taskFiltersState by mutableStateOf(TaskFilters())

    /** Space currently shown on Capture; shared so Tasks opens on the same colour. */
    var space: Int
        get() = spaceState
        set(v) {
            if (sharedSpaceNavigationState) selectSpaceScope(v) else {
                val changed = spaceState != v
                spaceState = v
                persistence?.setSetting("space", v.toString())
                if (changed) recordSpaceChoice(v)
            }
        }

    var spaceOpening: SpaceOpeningPreferences
        get() = spaceOpeningState
        set(v) {
            spaceOpeningState = v.remap { it.takeIf { index -> index in Spaces.indices } }
            persistence?.setSetting("spaceOpening", spaceOpeningState.encode())
        }

    private fun recordSpaceChoice(index: Int, now: LocalDateTime = LocalDateTime.now()) {
        if (!applyingOpening && index in Spaces.indices) {
            val updated = spaceOpeningState.record(index, now)
            if (updated != spaceOpeningState) spaceOpening = updated
        }
    }

    /** Notification target > explicit schedule > local habit classifier > unchanged last space. */
    fun applyOpeningSpace(notificationTaskId: Int? = null, now: LocalDateTime = LocalDateTime.now()): Int? {
        val notificationSpace = task(notificationTaskId)?.space
        val chosen = notificationSpace ?: spaceOpeningState.choose(now, Spaces.indices.toSet())
        if (chosen != null && chosen in Spaces.indices) {
            applyingOpening = true
            try { selectSpaceScope(chosen) } finally { applyingOpening = false }
        }
        // A task notification is explicit user intent. Predictions/rules do not train themselves.
        if (notificationSpace != null) recordSpaceChoice(notificationSpace, now)
        else if (chosen == null) recordSpaceChoice(space, now)
        return chosen
    }

    /** Order and visibility of the primary navigation, shared by all screens and included in backups. */
    var navigation: NavigationPreferences
        get() = navigationState
        set(v) {
            navigationState = v.normalized()
            navigationState.settings().forEach { (k, value) -> persistence?.setSetting(k, value) }
        }

    /** Labs: opt-in trial of one space selection across Add, Tasks, Notes and Focus. */
    var sharedSpaceNavigation: Boolean
        get() = sharedSpaceNavigationState
        set(v) {
            sharedSpaceNavigationState = v
            persistence?.setSetting("sharedSpaceNavigation", v.toString())
            if (v) selectSpaceScope(spaceState)
        }

    /** Overview screens allow All (-1); Add keeps its last concrete destination until it is opened. */
    val sharedSpaceScope: Int get() = tasksSpaceState.takeIf { it in Spaces.indices } ?: -1

    fun selectSpaceScope(index: Int) {
        val chosen = index.takeIf { it in Spaces.indices } ?: -1
        if (chosen != tasksSpaceState) taskFilters = taskFiltersState.forOtherSpace()
        if (chosen != notesSpaceState) noteFilters = noteFiltersState.forOtherSpace()
        tasksSpace = chosen
        notesSpace = chosen
        if (chosen >= 0) {
            val changed = spaceState != chosen
            spaceState = chosen
            persistence?.setSetting("space", chosen.toString())
            if (changed) recordSpaceChoice(chosen)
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

    /** The Preview and Project tiles under the text on Add. */
    var showAddTiles: Boolean
        get() = showAddTilesState
        set(v) {
            showAddTilesState = v
            persistence?.setSetting("taskTiles", v.toString())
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
    val legacyName: String? get() = persistence?.getSetting("profileName")

    /** Meeting mode options: pull out tasks, write the minutes. */
    var meetingTasks: Boolean
        get() = meetingTasksState
        set(v) {
            meetingTasksState = v
            persistence?.setSetting("meetingTasks", v.toString())
        }

    var meetingMinutes: Boolean
        get() = meetingMinutesState
        set(v) {
            meetingMinutesState = v
            persistence?.setSetting("meetingMinutes", v.toString())
        }

    /** Neutral headers instead of space colours ([Appearance.lowColour]). */
    var lowColour: Boolean
        get() = Appearance.lowColour
        set(v) {
            Appearance.lowColour = v
            persistence?.setSetting("lowColour", v.toString())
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
            onRemindersChanged()
        }

    /** When the morning summary comes (today's tasks, the overdue ones, the deadlines), or null: off, the default. */
    var summaryAt: LocalTime?
        get() = summaryAtState
        set(v) {
            summaryAtState = v
            persistence?.setSetting("summary", v?.toString() ?: "off")
            onRemindersChanged()
        }

    /** When the evening summary comes (what's left today, tomorrow's tasks and deadlines), or null: off, the default. */
    var eveningAt: LocalTime?
        get() = eveningAtState
        set(v) {
            eveningAtState = v
            persistence?.setSetting("evening", v?.toString() ?: "off")
            onRemindersChanged()
        }

    /** A backup a day on the phone, the last 7 ([AutoBackup]): on by default. */
    var autoBackup: Boolean
        get() = autoBackupState
        set(v) {
            autoBackupState = v
            persistence?.setSetting("autoBackup", v.toString())
        }

    /** The language dictation was last in ("en", "it"), or "" for the phone's first. */
    var speechLanguage: String
        get() = speechLanguageState
        set(v) {
            speechLanguageState = v
            persistence?.setSetting("speechLanguage", v)
        }

    /** What swiping a task to the right does (Complete, by default). */
    var swipeRight: SwipeAction
        get() = swipeRightState
        set(v) {
            swipeRightState = v
            persistence?.setSetting("swipeRight", v.name)
        }

    /** What swiping a task to the left does (Snooze a day, by default). */
    var swipeLeft: SwipeAction
        get() = swipeLeftState
        set(v) {
            swipeLeftState = v
            persistence?.setSetting("swipeLeft", v.name)
        }

    /** The space Tasks shows, or -1 for all of them: as it was left, like [taskFilters]. */
    var tasksSpace: Int
        get() = tasksSpaceState
        set(v) {
            tasksSpaceState = v
            persistence?.setSetting("tasksSpace", v.toString())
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
            persistence?.setSetting("tasksHideDone", v.hideDone.toString())
        }

    /** Notes and archive share their last chosen space and filters; templates stay independent. */
    var notesSpace: Int
        get() = notesSpaceState
        set(v) {
            notesSpaceState = v.takeIf { it in Spaces.indices } ?: -1
            persistence?.setSetting("notesSpace", notesSpaceState.toString())
        }

    var noteFilters: NoteFilters
        get() = noteFiltersState
        set(v) {
            noteFiltersState = v
            noteFilterSettings().forEach { (k, value) -> persistence?.setSetting(k, value) }
        }

    private fun noteFilterSettings() = mapOf(
        "notesKind" to noteFiltersState.kind.name, "notesPin" to noteFiltersState.pin.name,
        "notesProject" to choice(noteFiltersState.project), "notesTag" to choice(noteFiltersState.tag),
        "notesContent" to noteFiltersState.content.name,
    )

    /** A filter that may be "any" (null), as a setting: "*" for any, "=" and the value otherwise ("=" alone is empty). */
    private fun choice(v: String?) = if (v == null) "*" else "=$v"
    private fun choiceOf(s: String?) = s?.takeIf { it.startsWith("=") }?.substring(1)

    /** Light, dark or as the phone (the default). [Appearance] holds it, so every screen follows. */
    var theme: ThemeMode
        get() = Appearance.theme
        set(v) {
            Appearance.theme = v
            persistence?.setSetting("theme", v.name.lowercase())
        }

    /**
     * Whether a Pallino Cloud account is connected. The remote AI (meetings) needs it; without it the app
     * stays fully offline and Meeting mode is hidden. Simulated in the prototype.
     */
    var cloudConnected: Boolean
        get() = cloudState
        set(v) {
            cloudState = v
            persistence?.setSetting("cloud", v.toString())
        }

    private var nextId = 100

    /** What has been deleted in the last [TRASH_DAYS] days, newest first: Profile → Trash, or Undo on the toast. */
    val trash = mutableStateListOf<Trashed>()

    /**
     * Tasks or notes already here before the user has a name (an install older than 0.9, or a backup restored on
     * the welcome screen): the welcome screen says they stay.
     */
    val hasOwnData: Boolean get() = tasks.isNotEmpty() || notes.isNotEmpty()

    init {
        val savedTasks = persistence?.loadTasks()
        val savedNotes = persistence?.loadNotes()
        val newStart = savedTasks == null && savedNotes == null
        tasks.addAll(savedTasks.orEmpty())
        notes.addAll(savedNotes.orEmpty())
        if (savedTasks == null) saveTasks()
        if (savedNotes == null) saveNotes()
        val savedSpaces = persistence?.loadSpaces()
        // tasks with no saved spaces are from before 0.10, when the three spaces were fixed
        setSpaces(savedSpaces ?: if (newStart) defaultSpaces() else legacySpaces())
        peopleOfTasks()
        // also when a duplicate name was numbered, a missing space added, or a person found in a task
        if (savedSpaces != Spaces.toList()) saveSpaces()
        val savedProjects = persistence?.loadProjects()
        projects.addAll(savedProjects.orEmpty())
        if (savedProjects == null) saveProjects()
        if (mergeSameNameProjects()) {
            saveProjects()
            saveTasks()
            saveNotes()
        }
        val savedPlaces = persistence?.loadPlaces()
        places.addAll(savedPlaces.orEmpty())
        if (savedPlaces == null) savePlaces()
        if (flattenSubtasks()) saveTasks()
        loadSettings()
        trash.addAll(persistence?.loadTrash().orEmpty())
        if (purgeTrash()) saveTrash()
        nextId = freeTaskId()
    }

    /** Above every task's id, the trashed ones too: a task put back keeps its id when it can. */
    private fun freeTaskId() = maxOf(100, ((tasks.map { it.id } + trash.flatMap { e -> e.tasks.map { it.id } }).maxOrNull() ?: 0) + 1)

    /**
     * Puts [list] in [Spaces], with enough spaces for every task and note to have one. Names are made unique:
     * data from before 0.14 (or an old backup) can have two spaces with the same name, and the second gets a number.
     */
    private fun setSpaces(list: List<Space>) {
        val all = mutableListOf<Space>()
        list.forEach { s -> all += s.copy(name = freeSpaceName(s.name.ifBlank { "Space ${all.size + 1}" }, all.map { it.name })) }
        val needed = maxOf(tasks.maxOfOrNull { it.space } ?: 0, notes.maxOfOrNull { it.space } ?: 0, projects.maxOfOrNull { it.space } ?: 0) + 1
        while (all.size < maxOf(needed, 1)) all += Space(freeSpaceName("Space ${all.size + 1}", all.map { it.name }), all.size % Palettes.size)
        Spaces.clear()
        Spaces.addAll(all)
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
     * notes. Returns whether anything changed.
     */
    private fun mergeSameNameProjects(): Boolean {
        val kept = mutableListOf<Project>()
        val into = mutableMapOf<String, String>()
        projects.forEach { p ->
            val same = kept.firstOrNull { it.space == p.space && sameProjectName(it.name, p.name) }
            if (same == null) kept += p else into[p.id] = same.id
        }
        if (into.isEmpty()) return false
        projects.removeAll { it.id in into }
        tasks.forEachIndexed { i, t -> t.projectId?.let(into::get)?.let { tasks[i] = t.copy(projectId = it) } }
        notes.forEachIndexed { i, n -> n.projectId?.let(into::get)?.let { notes[i] = n.copy(projectId = it) } }
        return true
    }

    /** Reads every preference from the database (defaults where none is saved). */
    private fun loadSettings(get: (String) -> String? = { persistence?.getSetting(it) }) {
        spaceOpeningState = SpaceOpeningPreferences.read(get("spaceOpening")).remap { it.takeIf { index -> index in Spaces.indices } }
        navigationState = NavigationPreferences.read(get("navigationOrder"), get("navigationHidden"))
        recentSearchesState = readRecentSearches(get("recentSearches"))
        spaceState = get("space")?.toIntOrNull()?.takeIf { it in Spaces.indices } ?: 0
        keyboardBarState = get("keyboardBar") != "false"
        firstNameState = get("user_first").orEmpty()
        lastNameState = get("user_last").orEmpty()
        showAddTilesState = get("taskTiles") != "false"
        // the beta is offline: the simulated cloud is off unless turned on
        cloudState = get("cloud") == "true"
        meetingTasksState = get("meetingTasks") != "false"
        meetingMinutesState = get("meetingMinutes") != "false"
        Appearance.theme = ThemeMode.entries.firstOrNull { it.name.equals(get("theme"), ignoreCase = true) } ?: ThemeMode.System
        Appearance.lowColour = get("lowColour") == "true"
        reminderLeadState = get("reminderLead").let { if (it == "off") null else it?.toIntOrNull() ?: 0 }
        summaryAtState = get("summary")?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
        eveningAtState = get("evening")?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
        swipeRightState = SwipeAction.entries.firstOrNull { it.name == get("swipeRight") } ?: SwipeAction.Complete
        swipeLeftState = SwipeAction.entries.firstOrNull { it.name == get("swipeLeft") } ?: SwipeAction.Snooze
        autoBackupState = get("autoBackup") != "false"
        speechLanguageState = get("speechLanguage").orEmpty()
        notesSpaceState = get("notesSpace")?.toIntOrNull()?.takeIf { it in Spaces.indices } ?: -1
        noteFiltersState = NoteFilters(
            kind = NoteKind.entries.firstOrNull { it.name == get("notesKind") } ?: NoteKind.Any,
            pin = NotePin.entries.firstOrNull { it.name == get("notesPin") } ?: NotePin.Any,
            project = choiceOf(get("notesProject")), tag = choiceOf(get("notesTag")),
            content = NoteContent.entries.firstOrNull { it.name == get("notesContent") } ?: NoteContent.Any,
        )
        tasksSpaceState = get("tasksSpace")?.toIntOrNull()?.takeIf { it in Spaces.indices } ?: -1
        val none = TaskFilters()
        taskFiltersState = TaskFilters(
            project = choiceOf(get("tasksProject")),
            prio = get("tasksPrio")?.toIntOrNull()?.takeIf { it in 0..NO_PRIORITY } ?: none.prio,
            who = choiceOf(get("tasksWho")),
            day = DayFilter.entries.firstOrNull { it.name == get("tasksDay") } ?: none.day,
            hideDone = get("tasksHideDone")?.toBooleanStrictOrNull() ?: none.hideDone,
        )
        sharedSpaceNavigationState = get("sharedSpaceNavigation") == "true"
        if (sharedSpaceNavigationState) {
            if (notesSpaceState != tasksSpaceState) noteFiltersState = noteFiltersState.forOtherSpace()
            notesSpaceState = tasksSpaceState
        }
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
        meetingJobs.clear()
        setSpaces(defaultSpaces())
        saveTasks()
        saveNotes()
        saveSpaces()
        saveProjects()
        persistence?.clearSettings()
        loadSettings { null }
        trash.clear()
        saveTrash()
        nextId = 100
    }

    /** Every preference, for a backup. */
    fun settingsSnapshot(): Map<String, String> = persistence?.allSettings() ?: buildMap {
        put("space", spaceState.toString())
        put("keyboardBar", keyboardBarState.toString())
        put("user_first", firstNameState)
        put("user_last", lastNameState)
        put("taskTiles", showAddTilesState.toString())
        put("cloud", cloudState.toString())
        put("meetingTasks", meetingTasksState.toString())
        put("meetingMinutes", meetingMinutesState.toString())
        put("theme", Appearance.theme.name.lowercase())
        put("lowColour", Appearance.lowColour.toString())
        put("reminderLead", reminderLeadState?.toString() ?: "off")
        put("summary", summaryAtState?.toString() ?: "off")
        put("evening", eveningAtState?.toString() ?: "off")
        put("swipeRight", swipeRightState.name)
        put("swipeLeft", swipeLeftState.name)
        put("autoBackup", autoBackupState.toString())
        put("speechLanguage", speechLanguageState)
        put("sharedSpaceNavigation", sharedSpaceNavigationState.toString())
        put("tasksSpace", tasksSpaceState.toString())
        put("notesSpace", notesSpaceState.toString())
        putAll(noteFilterSettings())
        putAll(navigationState.settings())
        put("spaceOpening", spaceOpeningState.encode())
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
        newSpaces: List<Space>? = null,
        newProjects: List<Project> = emptyList(),
        newPlaces: List<Place> = emptyList(),
    ) {
        places.clear()
        places.addAll(newPlaces)
        savePlaces()
        // a backup's days count from the day it was read
        today = LocalDate.now()
        tasks.clear()
        tasks.addAll(newTasks)
        notes.clear()
        notes.addAll(newNotes)
        projects.clear()
        projects.addAll(newProjects)
        meetingJobs.clear()
        setSpaces(newSpaces ?: legacySpaces())
        peopleOfTasks()
        flattenSubtasks()
        mergeSameNameProjects()
        saveTasks()
        saveNotes()
        saveSpaces()
        saveProjects()
        if (settings != null) takeSettings(settings)
        if (spaceState !in Spaces.indices) space = 0
        nextId = maxOf(100, (tasks.maxOfOrNull { it.id } ?: 0) + 1)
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
        // the backup's days count from the day it was read
        keepDates()
        val empty = tasks.isEmpty() && notes.isEmpty() && projects.isEmpty() && trash.isEmpty() && meetingJobs.isEmpty() &&
            Spaces.toList() == defaultSpaces()
        if (empty) Spaces.clear()
        // enough spaces for every task, note and project, as when a backup replaces everything
        val theirs = (b.spaces ?: legacySpaces()).toMutableList()
        val needed = maxOf(b.tasks.maxOfOrNull { it.space } ?: 0, b.notes.maxOfOrNull { it.space } ?: 0, b.projects.maxOfOrNull { it.space } ?: 0) + 1
        while (theirs.size < needed) theirs += Space("Space ${theirs.size + 1}", theirs.size % Palettes.size)
        val spaceOf = theirs.map(::joinSpace)
        if (Spaces.isEmpty()) Spaces.addAll(defaultSpaces())

        val projectOf = b.projects.associate { p ->
            val space = spaceOf[p.space]
            val here = projects.firstOrNull { it.id == p.id && it.space == space }
                ?: projects.firstOrNull { it.space == space && sameProjectName(it.name, p.name) }
                ?: Project(p.id.takeIf { id -> projects.none { it.id == id } } ?: UUID.randomUUID().toString(), space, p.name.trim()).also { projects += it }
            p.id to here.id
        }
        b.places.filter { p -> places.none { it.name.equals(p.name, ignoreCase = true) } }
            .forEach { p -> places += p.copy(id = p.id.takeIf { id -> places.none { it.id == id } } ?: UUID.randomUUID().toString()) }

        val noteOf = mutableMapOf<String, String>()
        val newNotes = mutableListOf<Note>()
        b.notes.forEach { n ->
            val m = n.copy(space = spaceOf[n.space], projectId = n.projectId?.let(projectOf::get))
            val here = notes.firstOrNull { it.id == n.id }
            if (here == m) noteOf[n.id] = n.id
            else m.copy(id = n.id.takeIf { id -> here == null && newNotes.none { it.id == id } } ?: newNoteId()).let { newNotes += it; noteOf[n.id] = it.id }
        }

        val byId = b.tasks.associateBy { it.id }
        val taskOf = mutableMapOf<Int, Int>()
        val added = mutableMapOf<Int, Task>()
        val matched = mutableSetOf<Int>()
        // parents first, so that their subtasks know their new id
        b.tasks.sortedBy { t -> generateSequence(t) { byId[it.parentId] }.take(b.tasks.size).count() }.forEach { t ->
            val m = t.copy(
                space = spaceOf[t.space], projectId = t.projectId?.let(projectOf::get),
                noteId = t.noteId?.let(noteOf::get), parentId = t.parentId?.let(taskOf::get),
            )
            val here = tasks.firstOrNull { it.id !in matched && it == m.copy(id = it.id) }
            if (here != null) {
                matched += here.id
                taskOf[t.id] = here.id
            } else m.copy(id = nextId++).let { added[t.id] = it; taskOf[t.id] = it.id }
        }
        notes.addAll(0, newNotes)
        // in the backup's order, above what is here
        tasks.addAll(0, b.tasks.mapNotNull { added[it.id] })
        peopleOfTasks()
        flattenSubtasks()
        saveTasks()
        saveNotes()
        saveSpaces()
        saveProjects()
        savePlaces()
        if (!hasUser) b.settings?.let(::takeSettings)
        if (spaceState !in Spaces.indices) space = 0
        return added.size to newNotes.size
    }

    /**
     * The index of the space with [s]'s name, which takes the people it doesn't have and [s]'s prompt if it has none;
     * without one, [s] is added at the end.
     */
    private fun joinSpace(s: Space): Int {
        val i = Spaces.indexOfFirst { sameSpaceName(it.name, s.name) }
        if (i < 0) {
            Spaces += s.copy(name = freeSpaceName(s.name.ifBlank { "Space ${Spaces.size + 1}" }, Spaces.map { it.name }))
            return Spaces.lastIndex
        }
        val here = Spaces[i]
        val people = s.people.filter { p -> here.people.none { personKey(it.name) == personKey(p.name) } }
        Spaces[i] = here.copy(prompt = here.prompt.ifBlank { s.prompt }, people = here.people + people)
        return i
    }

    /**
     * Adds notes read from Markdown files to [space] (the files don't say which space they're from). The tasks
     * listed in their front matter are linked when a task with that title exists in the space, otherwise created.
     */
    fun importNotes(imported: List<ImportedNote>, space: Int): Int {
        imported.forEach { m ->
            val project = m.project?.let { name -> addProject(space, name) }
            val n = addNote(Note("", space, m.title, m.body, tags = m.tags, projectId = project?.id, type = m.type))
            (if (n.isTemplate) emptyList() else m.tasks).forEach { title ->
                val i = tasks.indexOfFirst { it.space == space && it.title.equals(title, true) && it.noteId == null }
                if (i >= 0) tasks[i] = tasks[i].copy(noteId = n.id) else tasks.add(0, Task(nextId++, space, title, day = 0, noteId = n.id, projectId = project?.id))
            }
        }
        saveTasks()
        return imported.size
    }

    private fun saveTasks() {
        keepDates()
        persistence?.saveTasks(tasks.toList())
        onRemindersChanged()
    }

    /**
     * Task days count from the day the tasks were loaded. When the date has changed since (the app stayed open
     * past midnight, or a reminder woke it up the next day), they move back by the days gone, so they keep meaning
     * the same dates. Done before saving, where stale days would push every date one day later, and when the app
     * comes back to the screen, so "Today" is today.
     */
    fun keepDates(now: LocalDate = LocalDate.now()) {
        val gone = (now.toEpochDay() - today.toEpochDay()).toInt()
        if (gone == 0) return
        today = now
        tasks.forEachIndexed { i, t ->
            if (t.day != null || t.deadline != null) tasks[i] = t.copy(day = t.day?.minus(gone), deadline = t.deadline?.minus(gone))
        }
    }
    private fun saveNotes() = persistence?.saveNotes(notes.toList())
    private fun saveSpaces() = persistence?.saveSpaces(Spaces.toList())
    private fun saveProjects() = persistence?.saveProjects(projects.toList())
    private fun savePlaces() = persistence?.savePlaces(places.toList())

    // ---------------------------------------------------------------- known locations

    val placeNames: List<String> get() = places.map { it.name }

    /** Adds a known location; false if the name is empty or already there. */
    fun addPlace(name: String): Boolean {
        val n = name.trim()
        if (n.isEmpty() || places.any { it.name.equals(n, true) }) return false
        places.add(Place(UUID.randomUUID().toString(), n))
        savePlaces()
        return true
    }

    fun renamePlace(id: String, name: String) {
        val i = places.indexOfFirst { it.id == id }
        val n = name.trim()
        if (i < 0 || n.isEmpty() || places.any { it.id != id && it.name.equals(n, true) }) return
        places[i] = places[i].copy(name = n)
        savePlaces()
    }

    /** Forgets a known location; tasks keep the place name they were saved with. */
    fun deletePlace(id: String) {
        places.removeAll { it.id == id }
        savePlaces()
    }

    // ---------------------------------------------------------------- spaces and projects

    /** Whether a space other than [except] is already called [name] (ignoring case and the spaces around it). */
    fun spaceNameTaken(name: String, except: Int? = null): Boolean =
        Spaces.withIndex().any { (i, s) -> i != except && sameSpaceName(s.name, name) }

    /** Adds a space at the end and returns its index. A name already in use gets a number: "New space 2". */
    fun addSpace(name: String, palette: Int): Int {
        Spaces.add(Space(freeSpaceName(name, Spaces.map { it.name }), palette))
        saveSpaces()
        return Spaces.lastIndex
    }

    /**
     * Saves a change to a space. Its name must be free: an empty name, or one another space already has, is not
     * taken (the old name stays) and the result is false.
     */
    fun updateSpace(index: Int, space: Space): Boolean {
        if (index !in Spaces.indices) return false
        val name = space.name.trim()
        val ok = name.isNotEmpty() && !spaceNameTaken(name, except = index)
        Spaces[index] = space.copy(name = if (ok) name else Spaces[index].name)
        saveSpaces()
        return ok
    }

    /**
     * Moves the space at [from] to position [to] (the order of the dots on Add and of every space list).
     * Spaces are referred to by position, so tasks, notes, projects and the current space follow it.
     */
    fun moveSpace(from: Int, to: Int) {
        if (from !in Spaces.indices || to !in Spaces.indices || from == to) return
        val order = buildList { addAll(Spaces.indices); add(to, removeAt(from)) } // new position → old index
        val newIndex = IntArray(order.size).also { m -> order.forEachIndexed { new, old -> m[old] = new } }
        fun map(s: Int) = if (s in newIndex.indices) newIndex[s] else s
        val moved = order.map { Spaces[it] }
        Spaces.clear()
        Spaces.addAll(moved)
        tasks.forEachIndexed { i, t -> tasks[i] = t.copy(space = map(t.space)) }
        notes.forEachIndexed { i, n -> notes[i] = n.copy(space = map(n.space)) }
        projects.forEachIndexed { i, p -> projects[i] = p.copy(space = map(p.space)) }
        meetingJobs.forEachIndexed { i, j -> meetingJobs[i] = j.copy(space = map(j.space)) }
        spaceOpening = spaceOpeningState.remap { map(it) }
        spaceState = map(spaceState)
        persistence?.setSetting("space", spaceState.toString())
        if (tasksSpaceState >= 0) tasksSpace = map(tasksSpaceState)
        if (notesSpaceState >= 0) notesSpace = map(notesSpaceState)
        saveSpaces()
        saveTasks()
        saveNotes()
        saveProjects()
    }

    fun spaceIsEmpty(index: Int) = tasks.none { it.space == index } && notes.none { it.space == index }

    /**
     * Removes a space. Its tasks, notes and projects move to space [moveTo], or are deleted with it when
     * [moveTo] is null. The spaces after it move down one place, and so does everything in them. The last
     * space can't be removed.
     */
    fun deleteSpace(index: Int, moveTo: Int? = null): Boolean {
        if (Spaces.size <= 1 || index !in Spaces.indices || moveTo == index || (moveTo != null && moveTo !in Spaces.indices)) return false
        // into the trash: the space, and (when not moved) what was in it, with the links others had to it
        val gone = Spaces[index]
        val goneTasks = if (moveTo == null) tasks.filter { it.space == index } else emptyList()
        val goneTaskIds = goneTasks.map { it.id }.toSet()
        val goneNotes = if (moveTo == null) notes.filter { it.space == index } else emptyList()
        val goneNoteIds = goneNotes.map { it.id }.toSet()
        val goneProjects = if (moveTo == null) projects.filter { it.space == index } else emptyList()
        val relinks = tasks.filter { it.space != index || moveTo != null }.flatMap { t ->
            listOfNotNull(
                t.parentId?.takeIf { it in goneTaskIds }?.let { Relink(LinkField.Parent, it.toString(), null, taskId = t.id) },
                t.noteId?.takeIf { it in goneNoteIds }?.let { Relink(LinkField.Note, it, null, taskId = t.id) },
            )
        }
        val content = listOfNotNull(
            goneTasks.size.takeIf { it > 0 }?.let { "$it " + if (it == 1) "task" else "tasks" },
            goneNotes.size.takeIf { it > 0 }?.let { "$it " + if (it == 1) "note" else "notes" },
        )
        toTrash(
            Trashed(
                "Space “${gone.name}”" + if (content.isEmpty()) "" else " with " + content.joinToString(" and "),
                tasks = goneTasks, taskIndex = tasks.indexOfFirst { it.id in goneTaskIds }.coerceAtLeast(0),
                notes = goneNotes, noteIndex = notes.indexOfFirst { it.id in goneNoteIds }.coerceAtLeast(0),
                projects = goneProjects, projectIndex = projects.indexOfFirst { it.space == index }.coerceAtLeast(0),
                space = gone, relinks = relinks,
            ),
        )
        if (moveTo != null) {
            tasks.forEachIndexed { i, t -> if (t.space == index) tasks[i] = t.copy(space = moveTo) }
            notes.forEachIndexed { i, n -> if (n.space == index) notes[i] = n.copy(space = moveTo) }
            projects.forEachIndexed { i, p -> if (p.space == index) projects[i] = p.copy(space = moveTo) }
            meetingJobs.forEachIndexed { i, j -> if (j.space == index) meetingJobs[i] = j.copy(space = moveTo) }
            // a project the other space already has by that name joins it
            mergeSameNameProjects()
        } else {
            val gone = tasks.filter { it.space == index }.map { it.id }.toSet()
            tasks.removeAll { it.id in gone }
            // subtasks left behind in other spaces become top-level
            tasks.forEachIndexed { i, t -> if (t.parentId in gone) tasks[i] = t.copy(parentId = null) }
            val goneNotes = notes.filter { it.space == index }.map { it.id }.toSet()
            notes.removeAll { it.id in goneNotes }
            tasks.forEachIndexed { i, t -> if (t.noteId in goneNotes) tasks[i] = t.copy(noteId = null) }
        }
        fun shift(s: Int) = if (s > index) s - 1 else s
        projects.removeAll { it.space == index }
        tasks.forEachIndexed { i, t -> if (t.space > index) tasks[i] = t.copy(space = shift(t.space)) }
        notes.forEachIndexed { i, n -> if (n.space > index) notes[i] = n.copy(space = shift(n.space)) }
        projects.forEachIndexed { i, p -> if (p.space > index) projects[i] = p.copy(space = shift(p.space)) }
        meetingJobs.removeAll { it.space == index }
        meetingJobs.forEachIndexed { i, j -> if (j.space > index) meetingJobs[i] = j.copy(space = shift(j.space)) }
        Spaces.removeAt(index)
        spaceOpening = spaceOpeningState.remap { if (it == index) null else shift(it) }
        spaceState = if (spaceState == index) shift(moveTo ?: 0) else shift(spaceState)
        persistence?.setSetting("space", spaceState.toString())
        // Tasks showing the space that went shows them all
        if (tasksSpaceState >= 0) tasksSpace = if (tasksSpaceState == index) -1 else shift(tasksSpaceState)
        if (notesSpaceState >= 0) notesSpace = if (notesSpaceState == index) -1 else shift(notesSpaceState)
        saveTasks()
        saveNotes()
        saveProjects()
        saveSpaces()
        return true
    }

    fun projectsIn(space: Int): List<Project> = projects.filter { it.space == space }

    fun project(id: String?): Project? = id?.let { pid -> projects.firstOrNull { it.id == pid } }

    /** Whether a project of [space] other than [except] is already called [name] ([sameProjectName]). */
    fun projectNameTaken(space: Int, name: String, except: String? = null): Boolean =
        projectsIn(space).any { it.id != except && sameProjectName(it.name, name) }

    /** Adds a project to [space]; names are unique in a space, so one it already has by that name is returned instead. */
    fun addProject(space: Int, name: String): Project {
        projectsIn(space).firstOrNull { sameProjectName(it.name, name) }?.let { return it }
        val p = Project(UUID.randomUUID().toString(), space, name.trim())
        projects.add(p)
        saveProjects()
        return p
    }

    /** A new name for a project; false (and the old name stays) when it is empty or another project of its space has it. */
    fun renameProject(id: String, name: String): Boolean {
        val i = projects.indexOfFirst { it.id == id }
        if (i < 0 || name.isBlank() || projectNameTaken(projects[i].space, name, except = id)) return false
        projects[i] = projects[i].copy(name = name.trim())
        saveProjects()
        return true
    }

    // ---------------------------------------------------------------- people of a space

    /** The names of the space's people. */
    fun peopleIn(space: Int): List<String> = Spaces.getOrNull(space)?.people.orEmpty().map { it.name }

    /** The person of [space] called [name], with their role there. */
    fun personIn(space: Int, name: String): Person? = Spaces.getOrNull(space)?.people?.firstOrNull { it.name == name }

    /**
     * Who [who] is in [space]: you for your first name, the person with that name (as it is written there), or a new
     * person of the space, the way an &word makes a project.
     */
    fun resolvePerson(space: Int, who: String): String {
        val found = personFor(space, who)
        if (found.isNotEmpty() && found != ME && peopleIn(space).none { it == found }) addPerson(space, found)
        return found
    }

    /** Who [who] is in [space], without adding anyone: you, the person as written there, or the name as typed. */
    fun personFor(space: Int, who: String): String {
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
            val s = Spaces.getOrNull(t.space) ?: return@forEach
            if (s.people.none { personKey(it.name) == personKey(t.who) }) Spaces[t.space] = s.copy(people = s.people + Person(t.who))
        }
    }

    private fun knowWho(t: Task): Task = if (t.who.isEmpty() || t.who == ME) t else t.copy(who = resolvePerson(t.space, t.who))

    private fun tidyName(s: String) = s.trim().replace(Regex("\\s+"), " ")

    /** Adds [name] to the space's people, with their [role] there; false when the name is empty or already there. */
    fun addPerson(space: Int, name: String, role: String = ""): Boolean {
        val n = tidyName(name)
        val s = Spaces.getOrNull(space) ?: return false
        if (n.isEmpty() || n.equals(ME, true) || s.people.any { personKey(it.name) == personKey(n) }) return false
        Spaces[space] = s.copy(people = s.people + Person(n, tidyName(role)))
        saveSpaces()
        return true
    }

    /**
     * Changes a person of the space: their name (the space's tasks assigned to them follow) and their role there.
     * False if the name is empty or another person has it.
     */
    fun editPerson(space: Int, old: String, name: String, role: String): Boolean {
        val n = tidyName(name)
        val s = Spaces.getOrNull(space) ?: return false
        if (n.isEmpty() || n.equals(ME, true) || s.people.any { it.name != old && personKey(it.name) == personKey(n) }) return false
        Spaces[space] = s.copy(people = s.people.map { if (it.name == old) Person(n, tidyName(role)) else it })
        if (n != old) tasks.forEachIndexed { i, t -> if (t.space == space && t.who == old) tasks[i] = t.copy(who = n) }
        saveSpaces()
        saveTasks()
        return true
    }

    /** A new name for a person of the space, keeping their role. */
    fun renamePerson(space: Int, old: String, name: String): Boolean =
        editPerson(space, old, name, personIn(space, old)?.role.orEmpty())

    /**
     * Takes [name] out of the space's people; the space's tasks assigned to them stay, assigned to nobody. Returns
     * what [restorePerson] needs to put it back (Undo).
     */
    fun removePerson(space: Int, name: String): RemovedPerson? {
        val s = Spaces.getOrNull(space) ?: return null
        val at = s.people.indexOfFirst { it.name == name }
        if (at < 0) return null
        val ids = tasks.filter { it.space == space && it.who == name }.map { it.id }
        Spaces[space] = s.copy(people = s.people.filterNot { it.name == name })
        tasks.forEachIndexed { i, t -> if (t.id in ids) tasks[i] = t.copy(who = "") }
        saveSpaces()
        saveTasks()
        return RemovedPerson(space, s.people[at], at, ids)
    }

    fun restorePerson(r: RemovedPerson) {
        val s = Spaces.getOrNull(r.space) ?: return
        if (s.people.none { it.name == r.person.name }) {
            Spaces[r.space] = s.copy(people = s.people.toMutableList().apply { add(r.at.coerceIn(0, size), r.person) })
        }
        tasks.forEachIndexed { i, t -> if (t.id in r.taskIds && t.who.isEmpty()) tasks[i] = t.copy(who = r.person.name) }
        saveSpaces()
        saveTasks()
    }

    /** The project of [space] that "&[token]" names, made if there is none. */
    fun resolveProject(space: Int, token: String): Project =
        addProject(space, projectNameFrom(token))

    /** Deletes a project (into the trash); its tasks and notes stay in the space, without a project. */
    fun deleteProject(id: String): Long? {
        val i = projects.indexOfFirst { it.id == id }
        if (i < 0) return null
        val p = projects[i]
        val relinks = tasks.filter { it.projectId == id }.map { Relink(LinkField.Project, id, null, taskId = it.id) } +
            notes.filter { it.projectId == id }.map { Relink(LinkField.Project, id, null, noteId = it.id) }
        val entry = toTrash(Trashed("Project “${p.name}”", projects = listOf(p), projectIndex = i, relinks = relinks))
        projects.removeAll { it.id == id }
        tasks.forEachIndexed { i, t -> if (t.projectId == id) tasks[i] = t.copy(projectId = null) }
        notes.forEachIndexed { i, n -> if (n.projectId == id) notes[i] = n.copy(projectId = null) }
        saveProjects()
        saveTasks()
        saveNotes()
        return entry
    }

    /** A project belongs to one space: a task or note moved elsewhere leaves it. Tags are [MAX_TAGS] at most. */
    private fun fit(task: Task) = task.copy(tags = capTags(task.tags)).let { original ->
        val r = original.recurrence
        val date = r?.let { original.day?.let { offset -> today.plusDays(offset.toLong()) } ?: it.first(today) }
        val t = if (r == null) original else original.copy(
            day = (date!!.toEpochDay() - today.toEpochDay()).toInt(),
            recurrence = r.copy(anchorDay = r.anchorDay ?: date.dayOfMonth),
        )
        if (t.projectId == null || project(t.projectId)?.space == t.space) t else t.copy(projectId = null)
    }
    private fun fit(note: Note) = note.copy(
        tags = capTags(note.tags),
        archived = note.archived && !note.isTemplate,
        pinned = note.pinned && !note.isTemplate,
    ).let { n ->
        if (n.projectId == null || project(n.projectId)?.space == n.space) n else n.copy(projectId = null)
    }

    /** What Focus ranks with: each space's prompt and the project names. */
    fun focusContext() = FocusContext(Spaces.map { spaceGuide(it.prompt) }, projects.associate { it.id to it.name }, Spaces.map { it.name })

    // ---------------------------------------------------------------- tasks and notes

    /** Adds a task and returns it with its new id. */
    fun addTask(task: Task): Task {
        val t = fit(knowWho(task.copy(id = nextId++)))
        tasks.add(0, t)
        saveTasks()
        return t
    }

    /** Adds a note (with a fresh UUID) and moves its #tags under it. */
    fun addNote(note: Note): Note {
        val n = fit(note.copy(id = newNoteId()))
        notes.add(0, n)
        commitNote(n.id)
        return notes.first { it.id == n.id }
    }

    /** Saves a separate reusable Markdown copy; the source note and its linked tasks stay as they are. */
    fun saveNoteAsTemplate(id: String): Note? {
        val source = note(id)?.takeUnless { it.isTemplate } ?: return null
        return addNote(source.copy(type = NoteType.Template, pinned = false, archived = false))
    }

    /** Each use gets a new id and independent text, with the template's space, project and tags. */
    fun useTemplate(id: String): Note? {
        val source = note(id)?.takeIf { it.isTemplate } ?: return null
        return addNote(source.copy(type = NoteType.Note, pinned = false, archived = false))
    }

    /**
     * Folds note [otherId] into [keepId] (see [mergeNotes]); the other note's tasks move to the kept one and the
     * other note goes to the trash (restoring it takes its tasks back). Returns the kept note.
     */
    fun mergeNotes(keepId: String, otherId: String): Note? {
        val keep = note(keepId) ?: return null
        val other = note(otherId) ?: return null
        if (keep.isTemplate || other.isTemplate) return null
        toTrash(
            Trashed(
                "Note “${other.title.ifBlank { "Untitled" }}”, merged into “${keep.title.ifBlank { "Untitled" }}”",
                notes = listOf(other), noteIndex = notes.indexOf(other),
                relinks = tasks.filter { it.noteId == otherId }.map { Relink(LinkField.Note, otherId, keepId, taskId = it.id) },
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
     * Settles a note after it has been written or edited: #tags in the title or text move to [Note.tags] (while there
     * is room, [MAX_TAGS]; the others leave the text all the same), and an &project puts the note in that project
     * (made if the space doesn't have it yet).
     */
    fun commitNote(id: String) {
        val i = notes.indexOfFirst { it.id == id }
        if (i < 0) return
        val n = notes[i]
        val tags = capTags(n.tags + noteTags(n.title + " " + n.body))
        val projectId = noteProjectToken(n.title + "\n" + n.body)?.let { resolveProject(n.space, it).id } ?: n.projectId
        val title = stripProjects(stripTags(n.title)).ifBlank { n.title.trim() }
        notes[i] = fit(n.copy(title = title, body = stripProjects(stripTags(n.body)), tags = tags, projectId = projectId))
        saveNotes()
    }

    fun note(id: String?): Note? = id?.let { nid -> notes.firstOrNull { it.id == nid } }

    /** The note a task belongs to, if it still exists. */
    fun noteForTask(taskId: Int): Note? = note(tasks.firstOrNull { it.id == taskId }?.noteId)

    fun tasksForNote(noteId: String): List<Task> = tasks.filter { it.noteId == noteId }

    /** Attaches a task to a note, or detaches it with null. */
    fun attachTask(taskId: Int, noteId: String?) {
        val i = tasks.indexOfFirst { it.id == taskId }
        if (i < 0 || note(noteId)?.isTemplate == true) return
        tasks[i] = tasks[i].copy(noteId = noteId)
        saveTasks()
    }

    /** Ticks a to-do in a note's text; to-dos and tasks are independent. */
    fun toggleTodo(noteId: String, line: Int) {
        val n = note(noteId) ?: return
        val body = toggleTodoLine(n.body, line)
        // in a list, a ticked item goes to the bottom
        updateNote(n.copy(body = if (n.type == NoteType.List) sinkDone(body) else body))
    }

    fun updateNote(note: Note) {
        val i = notes.indexOfFirst { it.id == note.id }
        if (i >= 0) notes[i] = fit(note)
        saveNotes()
    }

    /** Puts a note (or a list) in the archive, or back in Notes with false; the rest stays as it is, its pin too. */
    fun archiveNote(id: String, archived: Boolean = true) {
        val i = notes.indexOfFirst { it.id == id }
        if (i < 0 || notes[i].isTemplate || notes[i].archived == archived) return
        notes[i] = notes[i].copy(archived = archived)
        saveNotes()
    }

    /** Deletes a note (into the trash); its tasks stay, without the link. */
    fun deleteNote(id: String): Long? {
        val i = notes.indexOfFirst { it.id == id }
        if (i < 0) return null
        val n = notes[i]
        val relinks = tasks.filter { it.noteId == id }.map { Relink(LinkField.Note, id, null, taskId = it.id) }
        val what = if (n.isTemplate) "Template" else "Note"
        val entry = toTrash(Trashed("$what “${n.title.ifBlank { "Untitled" }}”", notes = listOf(n), noteIndex = i, relinks = relinks))
        notes.removeAt(i)
        var changed = false
        tasks.forEachIndexed { i, t ->
            if (t.noteId == id) {
                tasks[i] = t.copy(noteId = null)
                changed = true
            }
        }
        saveNotes()
        if (changed) saveTasks()
        return entry
    }

    /** Saves a change to a task. Its subtasks in its space that were in its project follow it to the new one. */
    fun updateTask(task: Task) {
        val i = tasks.indexOfFirst { it.id == task.id }
        if (i >= 0) {
            val before = tasks[i]
            val edited = if (task.day != before.day && task.recurrence == before.recurrence)
                task.copy(recurrence = task.recurrence?.copy(anchorDay = null)) else task
            val now = fit(knowWho(edited))
            tasks[i] = now
            if (now.projectId != before.projectId) {
                tasks.forEachIndexed { j, c ->
                    if (c.parentId == now.id && c.space == now.space && c.projectId == before.projectId) tasks[j] = c.copy(projectId = now.projectId)
                }
            }
        }
        saveTasks()
    }

    /** Deletes one task into the trash (subtasks it has stay as they are); [restore] with what it returns puts it back. */
    fun deleteTask(id: Int): Long? {
        val i = tasks.indexOfFirst { it.id == id }
        if (i < 0) return null
        val t = tasks[i]
        val entry = toTrash(Trashed("Task “${t.title}”", tasks = listOf(t), taskIndex = i))
        tasks.removeAt(i)
        saveTasks()
        return entry
    }

    fun toggleTask(id: Int) {
        val t = task(id) ?: return
        if (!t.done) setDone(id) else updateTask(t.copy(done = false))
    }

    /** Completes this occurrence; a habit stays open with the same id and its next date. */
    fun setDone(id: Int) {
        keepDates()
        if (completeOccurrence(id)) saveTasks()
    }

    /** Mutates one occurrence in memory; tree completion persists the whole change together. */
    private fun completeOccurrence(id: Int): Boolean {
        val t = task(id) ?: return false
        if (t.done) return false
        val i = tasks.indexOfFirst { it.id == id }
        val r = t.recurrence
        if (r == null) {
            tasks[i] = t.copy(done = true)
        } else {
            val scheduled = today.plusDays((t.day ?: 0).toLong())
            val next = r.next(scheduled, today)
            val nextDay = (next.toEpochDay() - today.toEpochDay()).toInt()
            tasks[i] = t.copy(
                day = nextDay, done = false,
                habit = t.habit.completed(r, scheduled, today),
                // Absolute reminders belong to this occurrence; relative ones follow the next date.
                reminders = t.reminders.filterIsInstance<Reminder.Before>(),
            )
            // Non-recurring subtasks start again with their parent; independent habits keep their own cadence.
            val shift = nextDay - (t.day ?: 0)
            tasks.forEachIndexed { j, child ->
                if (child.parentId == id && child.recurrence == null) tasks[j] = child.copy(
                    done = false, day = child.day?.plus(shift),
                    reminders = child.reminders.filterIsInstance<Reminder.Before>(),
                )
            }
        }
        return true
    }

    /** Restores a completion snapshot, including habit dates/statistics and subtasks, in one write. */
    fun restoreTasks(before: List<Task>) {
        before.forEach { t ->
            val i = tasks.indexOfFirst { it.id == t.id }
            if (i >= 0) tasks[i] = fit(t)
        }
        saveTasks()
    }

    /** Moves a task to tomorrow: the day after its own, or after today when it was overdue or had no date. */
    fun moveToTomorrow(id: Int) {
        val i = tasks.indexOfFirst { it.id == id }
        if (i < 0) return
        tasks[i] = fit(tasks[i].copy(day = maxOf(tasks[i].day ?: 0, 0) + 1, recurrence = tasks[i].recurrence?.copy(anchorDay = null)))
        saveTasks()
    }

    /** Adds a reminder at [at] to a task ("In 1 h" on a notification). */
    fun remindAgain(id: Int, at: LocalDateTime) {
        val i = tasks.indexOfFirst { it.id == id }
        if (i < 0) return
        tasks[i] = tasks[i].copy(reminders = tasks[i].reminders + Reminder.At(at))
        saveTasks()
    }

    /** Takes off the reminders set at a moment that has come: they have gone off. Ones before the task stay. */
    fun dropPastReminders(now: LocalDateTime) {
        var changed = false
        tasks.forEachIndexed { i, t ->
            val left = t.reminders.filterNot { it is Reminder.At && !it.time.isAfter(now) }
            if (left.size != t.reminders.size) {
                tasks[i] = t.copy(reminders = left)
                changed = true
            }
        }
        if (changed) saveTasks()
    }

    // ---------------------------------------------------------------- subtasks

    fun task(id: Int?): Task? = id?.let { tid -> tasks.firstOrNull { it.id == tid } }

    /** Direct subtasks, in list order. */
    fun children(id: Int): List<Task> = tasks.filter { it.parentId == id }

    /** Every task below [id], at any depth (safe against loops in the data). */
    fun descendants(id: Int): List<Task> {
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
    fun progress(id: Int): Pair<Int, Int> = descendants(id).let { d -> d.count { it.done } to d.size }

    /** The parents of [id], top-level first. */
    fun ancestors(id: Int): List<Task> {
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
    fun canHaveSubtasks(id: Int): Boolean = task(id)?.parentId == null

    /** Tasks that [childId] could be put under: top-level, in its space, not itself. Empty if it has subtasks. */
    fun parentCandidates(childId: Int): List<Task> {
        val child = task(childId) ?: return emptyList()
        if (children(childId).isNotEmpty()) return emptyList()
        return tasks.filter { it.id != childId && it.parentId == null && it.space == child.space && !it.done }
    }

    /** Tasks that could become subtasks of [parentId]: top-level, without subtasks, in its space. */
    fun subtaskCandidates(parentId: Int): List<Task> {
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
    fun setParent(childId: Int, parentId: Int?): Boolean {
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
     * project: one under another becomes its subtask when that one is created too, otherwise a task of its own.
     */
    fun addProposed(proposed: List<Proposed>, picked: List<Int>, projectId: String?): List<Task> {
        val made = mutableMapOf<Int, Task>()
        picked.sorted().forEach { i ->
            val p = proposed.getOrNull(i) ?: return@forEach
            val t = p.task.copy(projectId = projectId)
            made[i] = p.parent?.let(made::get)?.let { addSubtask(it.id, t) } ?: addTask(t)
        }
        return made.values.toList()
    }

    fun addSubtask(parentId: Int, sub: Task): Task? {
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
    fun completeTree(id: Int) {
        // Children first, so a recurring parent can reset them for the next occurrence.
        keepDates()
        var changed = false
        (descendants(id).map { it.id }.reversed() + id).forEach { if (completeOccurrence(it)) changed = true }
        if (changed) saveTasks()
    }

    /** Deletes a task with all its subtasks. */
    fun deleteTree(id: Int): Long? {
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
        saveTasks()
        return entry
    }

    /** Deletes a task (into the trash) but keeps its subtasks, moving them up one level. */
    fun deleteKeepingSubtasks(id: Int): Long? {
        val t = task(id) ?: return null
        val relinks = tasks.filter { it.parentId == id }.map { Relink(LinkField.Parent, id.toString(), t.parentId?.toString(), taskId = it.id) }
        val entry = toTrash(Trashed("Task “${t.title}”", tasks = listOf(t), taskIndex = tasks.indexOf(t), relinks = relinks))
        tasks.forEachIndexed { i, c -> if (c.parentId == id) tasks[i] = c.copy(parentId = t.parentId) }
        tasks.removeAll { it.id == id }
        saveTasks()
        return entry
    }

    // ---------------------------------------------------------------- trash

    private fun saveTrash() = persistence?.saveTrash(trash.toList())

    /** Forgets what has been in the trash longer than [TRASH_DAYS] days; true if something went. */
    private fun purgeTrash(now: LocalDateTime = LocalDateTime.now()): Boolean = trash.removeAll { it.at.isBefore(now.minusDays(TRASH_DAYS)) }

    /** Puts [e] in the trash, before what it holds is removed: with when, today's date and the spaces as they are. */
    private fun toTrash(e: Trashed): Long {
        keepDates()
        // the time it happened, and a different one for two deletions in the same millisecond
        val id = maxOf(System.currentTimeMillis(), (trash.maxOfOrNull { it.id } ?: 0) + 1)
        trash.add(0, e.copy(id = id, at = LocalDateTime.now(), base = today, spaceNames = Spaces.map { it.name }))
        purgeTrash()
        saveTrash()
        return id
    }

    /**
     * Puts trash entry [id] back: its space at the end of the spaces (with a number if its name is taken now), its
     * projects, notes and tasks where they were, and the links that the deletion took from what stayed. A task whose
     * id is in use again gets a new one; days move with the calendar. False when there is no such entry.
     */
    fun restore(id: Long?): Boolean {
        val e = trash.firstOrNull { it.id == id } ?: return false
        keepDates()
        // spaces by name, as they may have moved since; the restored space is the new last one
        val newSpace = e.space?.let { s ->
            Spaces.add(s.copy(name = freeSpaceName(s.name, Spaces.map { it.name })))
            Spaces.lastIndex
        }
        fun spaceOf(old: Int): Int {
            val name = e.spaceNames.getOrNull(old)
            if (e.space != null && name != null && name == e.space.name && newSpace != null) return newSpace
            return Spaces.indexOfFirst { name != null && sameSpaceName(it.name, name) }.takeIf { it >= 0 } ?: old.takeIf { it in Spaces.indices } ?: 0
        }
        // a project whose name its space has given to another one since joins that one
        val projectOf = mutableMapOf<String, String>()
        e.projects.filter { p -> projects.none { it.id == p.id } }.reversed().forEach { p ->
            val space = spaceOf(p.space)
            val same = projects.firstOrNull { it.space == space && sameProjectName(it.name, p.name) }
            if (same != null) projectOf[p.id] = same.id else projects.add(e.projectIndex.coerceIn(0, projects.size), p.copy(space = space))
        }
        fun projectOf(id: String?) = id?.let { projectOf[it] ?: it }
        e.notes.filter { n -> notes.none { it.id == n.id } }.reversed().forEach { n ->
            notes.add(e.noteIndex.coerceIn(0, notes.size), fit(n.copy(space = spaceOf(n.space), projectId = projectOf(n.projectId))))
        }
        // ids: kept when free, else new ones (and the subtasks follow)
        val used = tasks.map { it.id }.toMutableSet()
        val ids = e.tasks.associate { t -> t.id to (if (t.id in used) nextId++ else t.id).also { used += it } }
        val shift = (e.base.toEpochDay() - today.toEpochDay()).toInt()
        e.tasks.reversed().forEach { t ->
            val parent = t.parentId?.let { ids[it] ?: it }?.takeIf { it in used }
            tasks.add(
                e.taskIndex.coerceIn(0, tasks.size),
                fit(
                    t.copy(
                        id = ids.getValue(t.id), space = spaceOf(t.space), parentId = parent,
                        day = t.day?.plus(shift), deadline = t.deadline?.plus(shift),
                        noteId = t.noteId?.takeIf { n -> notes.any { it.id == n } },
                        projectId = projectOf(t.projectId)?.takeIf { p -> projects.any { it.id == p } },
                    ),
                ),
            )
        }
        // the links of what stayed, if nothing has changed them since
        e.relinks.forEach { r ->
            val before = when (r.field) {
                LinkField.Parent -> r.before.toIntOrNull()?.let { ids[it] ?: it }?.toString()
                LinkField.Project -> projectOf(r.before)
                LinkField.Note -> r.before
            }
            r.taskId?.let { tid ->
                val i = tasks.indexOfFirst { it.id == tid }
                if (i < 0) return@let
                val t = tasks[i]
                tasks[i] = when (r.field) {
                    LinkField.Parent -> if (t.parentId?.toString() == r.after && before?.toIntOrNull() in used) t.copy(parentId = before?.toIntOrNull()) else t
                    LinkField.Note -> if (t.noteId == r.after && notes.any { it.id == before }) t.copy(noteId = before) else t
                    LinkField.Project -> if (t.projectId == r.after) fit(t.copy(projectId = before)) else t
                }
            }
            r.noteId?.let { nid ->
                val i = notes.indexOfFirst { it.id == nid }
                if (i >= 0 && r.field == LinkField.Project && notes[i].projectId == r.after) notes[i] = fit(notes[i].copy(projectId = before))
            }
        }
        nextId = maxOf(nextId, freeTaskId())
        trash.remove(e)
        peopleOfTasks()
        saveSpaces()
        saveProjects()
        saveNotes()
        saveTasks()
        saveTrash()
        return true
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

    /** Hands a recorded meeting to the remote AI; it comes back later as a [MeetingJob] that is [MeetingJob.ready]. */
    fun submitMeeting(space: Int, heard: Int, pullTasks: Boolean, writeMinutes: Boolean): MeetingJob {
        val job = MeetingJob(UUID.randomUUID().toString(), space, heard, pullTasks, writeMinutes)
        meetingJobs.add(job)
        return job
    }

    fun markMeetingReady(id: String) {
        val i = meetingJobs.indexOfFirst { it.id == id }
        if (i >= 0) meetingJobs[i] = meetingJobs[i].copy(ready = true)
    }

    fun dismissMeeting(id: String) {
        meetingJobs.removeAll { it.id == id }
    }
}
