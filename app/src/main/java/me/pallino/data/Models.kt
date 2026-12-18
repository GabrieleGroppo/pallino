package me.pallino.data

import me.pallino.logic.projectKey
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

/**
 * A space (University, Personal…), known by its [id]; its place among the spaces is its position in the list. [prompt]
 * tells the AI what matters in this space (Focus ranks with it); [people] are the ones its tasks can be assigned to.
 * How it is drawn (its palette's tones) belongs to the UI (`ui/theme`).
 */
data class Space(
    val name: String,
    val palette: Int = 0,
    val prompt: String = "",
    val people: List<Person> = emptyList(),
    val id: SpaceId = SpaceId.new(),
)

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

/** A place the user goes often ("Home", "Main library"). Tasks name it with "at …". */
data class Place(val id: PlaceId, val name: String)

/**
 * A project inside a space (no subprojects). Tasks and notes can belong to one. [icon] is the key of the icon the user
 * chose for it ("book", "code"…), empty for none; the UI draws it (`ui/projects/ProjectIcons`), a folder when it has none
 * or doesn't know the key. It stays on this phone and in backups: Pallino Cloud keeps only the name.
 */
data class Project(val id: ProjectId, val space: SpaceId, val name: String, val icon: String = "")

/**
 * Two project names are the same project when they differ only in case, spaces or punctuation, as "&" reads them
 * ([projectKey]: "Charity dinner", "charity-dinner"). A name of only symbols is compared as written.
 */
fun sameProjectName(a: String, b: String): Boolean {
    val ka = projectKey(a)
    val kb = projectKey(b)
    return if (ka.isEmpty() || kb.isEmpty()) a.trim().equals(b.trim(), ignoreCase = true) else ka == kb
}

/** A project with its space, as an operation on it says it, since two spaces can have one by that name: "University.Thesis". */
fun qualifiedProjectName(space: String, project: String): String = "$space.$project"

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
    /** Starts the task, or puts it back to do when it was started by hand. */
    Start("In progress"),
}

data class Task(
    val id: TaskId,
    val space: SpaceId,
    val title: String,
    val desc: String = "",
    /** The day it is planned for, or null when the task has no date (it sits in the Inbox). */
    val day: LocalDate? = null,
    val time: String = "",
    /** The day it must be done by, or null when there is no deadline. */
    val deadline: LocalDate? = null,
    /** The deadline's time, written like [time] ("5:00 PM"); empty for any time that day. */
    val deadlineTime: String = "",
    /** 1 (urgent) to 4 (none). */
    val prio: Int = 4,
    /**
     * How long it takes, from a minute to a day ("~1h30" when it was written); null when nobody said. With [day] and
     * [time] it is a block of that day.
     */
    val duration: Duration? = null,
    val tags: List<String> = emptyList(),
    /** Who it is for: [ME], a person of its space by name, or empty for nobody. One made without saying it is yours. */
    val who: String = "",
    val location: String = "",
    val done: Boolean = false,
    /**
     * Started by hand: in progress before its time, or without one. A task with a day and a time is in progress on its
     * own once they have come ([me.pallino.logic.tasks.statusAt]); completing, snoozing or moving it later
     * puts this back to false.
     */
    val started: Boolean = false,
    /** The note this task belongs to. The link goes one way: the note's text knows nothing about it. */
    val noteId: NoteId? = null,
    /** The task this is a subtask of. Two levels only: a subtask has no subtasks ([MAX_TASK_LEVELS]). */
    val parentId: TaskId? = null,
    /** The project in its space, if any. */
    val projectId: ProjectId? = null,
    /** Reminders set for this task (";…" when it was written); the one at its time comes from the settings. */
    val reminders: List<Reminder> = emptyList(),
    val recurrence: Recurrence? = null,
    val habit: HabitProgress = HabitProgress(),
    /**
     * The words it was made from, as they were then: of its note, when it was extracted (extracting the note again
     * leaves the task as it is while those words are still there); as written on Add, when AI tidied it (shown on
     * its page). Empty otherwise, or for one extracted before Pallino kept them.
     */
    val source: String = "",
)

/** A task and its subtasks; subtasks can't have their own. */
const val MAX_TASK_LEVELS = 2

/** The longest a task can take ([Task.duration]), in minutes: a day. Longer is no block of a day. */
const val MAX_DURATION_MINUTES = me.pallino.data.tasks.MAX_DURATION_MINUTES

/** Tags of a task, note or list: three at most. */
const val MAX_TAGS = me.pallino.data.tasks.MAX_TAGS

/** [tags] without repeats (whatever the case), the first [MAX_TAGS] of them: the ones written later are left out. */
fun capTags(tags: List<String>): List<String> = me.pallino.data.tasks.capTags(tags)

/** [this] with its lines ending in "\n", the only end what reads a note knows: text from Windows ends in "\r\n". */
fun String.withPlainLineEnds(): String = if ('\r' in this) replace("\r\n", "\n").replace('\r', '\n') else this

/** A note: a title, a Markdown body and its tags (kept apart from the text). */
data class Note(
    val id: NoteId,
    val space: SpaceId,
    val title: String,
    val body: String,
    val pinned: Boolean = false,
    val tags: List<String> = emptyList(),
    val projectId: ProjectId? = null,
    val type: NoteType = NoteType.Note,
    /** In the archive: out of Notes (and of the lists that pick a note), still searched. A pinned one stays pinned for when it comes back. */
    val archived: Boolean = false,
    /** When the note was made (a copy or a note from a template is made anew); null for notes from before it was kept. */
    val createdAt: Instant? = null,
) {
    /** A reusable Markdown note, listed in Templates rather than Notes or the archive. */
    val isTemplate: Boolean get() = type == NoteType.Template
}

/**
 * What a note is, saved with it ("type" in the database, the backup and the .pallino front matter): text, or a
 * list, bookmark or reusable Markdown template. A list's body is Markdown too (one "- " or "- [ ] " per item).
 * A bookmark keeps its web link, description and image in its Markdown body, followed by personal notes.
 */
enum class NoteType {
    Note, List, Template, Bookmark;

    /** As written in the database and in files: "note", "list", "template", "bookmark". */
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

/** A person taken out of a space ([DataEditor.removePerson]): where they were, and the tasks that were theirs. */
data class RemovedPerson(val space: SpaceId, val person: Person, val at: Int, val taskIds: List<TaskId>)

/** [Task.who] for a task assigned to you; otherwise it is a person's name, or empty for nobody. */
const val ME = me.pallino.data.tasks.ME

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

