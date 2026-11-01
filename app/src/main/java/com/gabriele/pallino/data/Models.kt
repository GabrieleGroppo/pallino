package com.gabriele.pallino.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.gabriele.pallino.logic.projectKey
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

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
