package me.pallino.logic

import me.pallino.data.Note
import me.pallino.data.notes.NoteHeader

/** Empty is a deliberate 'no tags' choice; null means any. */
const val NO_TAG = ""

enum class NotePin(val label: String) { Any("Any"), Pinned("Pinned"), Unpinned("Not pinned") }
enum class NoteContent(val label: String) {
    Any("Any"), Checklist("With a checklist"), Open("With unchecked items"), Done("All items checked"), NoChecklist("No checklist");

    fun matches(note: Note): Boolean = matches { NoteStats(note.body) }

    /** A note with [todos] to-dos outside code, [done] of them ticked. */
    fun matches(todos: Int, done: Int): Boolean = when (this) {
        Any -> true
        Checklist -> todos > 0
        Open -> todos > done
        Done -> todos > 0 && todos == done
        NoChecklist -> todos == 0
    }

    /** With [stats] of the note already read, or read only when they count. */
    fun matches(stats: () -> NoteStats): Boolean {
        if (this == Any) return true
        val stats = stats()
        return when (this) {
            Any -> true
            Checklist -> stats.todos > 0
            Open -> stats.todosOpen > 0
            Done -> stats.todos > 0 && stats.todosOpen == 0
            NoChecklist -> stats.todos == 0
        }
    }
}

fun Note.filterTags(): List<String> {
    return (tags + noteTags("$title $body")).distinctBy { it.lowercase() }
}

/**
 * Composable filters for Notes and its archive; templates have their own library. A "kind" kept by earlier versions
 * (text notes or bookmarks, Notes' two tabs) isn't read: every note is a note.
 */
data class NoteFilters(
    val pin: NotePin = NotePin.Any,
    val project: String? = null,
    val tag: String? = null,
    val content: NoteContent = NoteContent.Any,
) {
    fun matches(note: Note): Boolean = matches(note, { note.filterTags() }) { NoteStats(note.body) }

    /** A note as a list reads it: its tags and to-dos are already worked out. */
    fun matches(note: NoteHeader): Boolean = !note.isTemplate &&
        (pin == NotePin.Any || note.pinned == (pin == NotePin.Pinned)) &&
        (project == null || (note.projectId?.value ?: NO_PROJECT) == project) &&
        (tag == null || if (tag == NO_TAG) note.filterTags.isEmpty() else note.filterTags.any { it.equals(tag, true) }) &&
        content.matches(note.todoTotal, note.todoDone)

    /** With [tags] ([filterTags]) and [stats] of [note] already read, or read only when they count. */
    fun matches(note: Note, tags: () -> List<String>, stats: () -> NoteStats): Boolean = !note.isTemplate &&
        (pin == NotePin.Any || note.pinned == (pin == NotePin.Pinned)) &&
        (project == null || (note.projectId?.value ?: NO_PROJECT) == project) &&
        (tag == null || if (tag == NO_TAG) tags().isEmpty() else tags().any { it.equals(tag, true) }) &&
        content.matches(stats)

    val any: Boolean get() = this != NoteFilters()

    /** Something is chosen besides the project, which the menu picks. */
    val anyBesidesProject: Boolean get() = copy(project = null).any

    /** On All ([toAll]) the projects aren't shown to be picked, so "no project" goes back to any too. */
    fun forOtherSpace(toAll: Boolean = false) = copy(project = project.takeIf { it == NO_PROJECT && !toAll }, tag = tag.takeIf { it == NO_TAG })
    fun keeping(projects: List<String>, tags: List<String>) = copy(
        project = project.takeIf { it == null || it == NO_PROJECT || it in projects },
        tag = tag.takeIf { it == null || it == NO_TAG || tags.any { t -> t.equals(it, true) } },
    )
}
