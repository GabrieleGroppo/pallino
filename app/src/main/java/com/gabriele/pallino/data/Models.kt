package com.gabriele.pallino.data

import androidx.compose.runtime.mutableStateListOf
import com.gabriele.pallino.logic.projectKey
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

/**
 * A space (University, Personal…). Spaces are referred to by their position in [Spaces]. [prompt] tells the AI what
 * matters in this space (Focus ranks with it); [people] are the ones its tasks can be assigned to. How it is drawn
 * (its palette's tones) belongs to the UI (`ui/theme`).
 */
data class Space(val name: String, val palette: Int = 0, val prompt: String = "", val people: List<Person> = emptyList())

/** How many colour palettes a space can have ([Space.palette] is one of 0 until this); the UI draws them. */
const val PALETTE_COUNT = 8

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
