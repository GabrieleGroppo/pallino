package me.pallino.ui.home

import me.pallino.data.Project
import me.pallino.data.ProjectId
import me.pallino.data.Space
import me.pallino.data.notes.NoteHeader
import me.pallino.data.settings.HomeShortcut
import me.pallino.logic.NO_PROJECT
import me.pallino.logic.notes.lastWrittenFirst
import me.pallino.ui.workspace.LOOSE_FOLDER
import me.pallino.ui.workspace.PathTarget
import me.pallino.ui.workspace.WorkspaceSection

/** A note or a folder Home can have a [shortcut] to, as it is now. */
data class ShortcutUi(
    val shortcut: HomeShortcut,
    val name: String,
    /** Its space, whose colour it has. */
    val space: Space,
    /** Where it is, after ~: "tasks/University" for a project, "notes/University/Thesis" for a note. */
    val where: String,
    /** The folder it opens; null for a note. */
    val folder: PathTarget.Overview? = null,
    /** The icon of a project. */
    val icon: String? = null,
)

/** All there can be a shortcut to: the notes, the ones written last first, then the folders of Tasks and Notes. */
fun shortcutChoices(spaces: List<Space>, projects: List<Project>, notes: List<NoteHeader>): List<ShortcutUi> {
    val spacesById = spaces.associateBy { it.id }
    val names: Map<ProjectId, String> = projects.associate { it.id to it.name }
    val ofNotes = notes.filter { !it.archived && !it.isTemplate }.lastWrittenFirst().mapNotNull { n ->
        val space = spacesById[n.space] ?: return@mapNotNull null
        val folder = n.projectId?.let(names::get) ?: LOOSE_FOLDER
        ShortcutUi(HomeShortcut.Note(n.id), n.title.ifBlank { "Untitled" }, space, "${WorkspaceSection.Notes.key}/${space.name}/$folder")
    }
    val folders = listOf(WorkspaceSection.Tasks, WorkspaceSection.Notes).flatMap { section ->
        val inNotes = section == WorkspaceSection.Notes
        spaces.flatMap { s ->
            val at = "${section.key}/${s.name}"
            listOf(
                ShortcutUi(HomeShortcut.Space(s.id, inNotes), s.name, s, section.key, PathTarget.Overview(section, s.id)),
                ShortcutUi(HomeShortcut.Space(s.id, inNotes, loose = true), LOOSE_FOLDER, s, at, PathTarget.Overview(section, s.id, NO_PROJECT)),
            ) + projects.filter { it.space == s.id }.map { p ->
                ShortcutUi(HomeShortcut.Project(p.id, inNotes), p.name, s, at, PathTarget.Overview(section, s.id, p.id.value), p.icon)
            }
        }
    }
    return ofNotes + folders
}

/** Those with every word of [query], between slashes or spaces, in their name or where they are; the ones it starts the name of first. */
fun List<ShortcutUi>.matching(query: String): List<ShortcutUi> {
    val words = query.lowercase().split('/', ' ', '~').filter(String::isNotBlank)
    if (words.isEmpty()) return this
    return filter { c -> "${c.where}/${c.name}".lowercase().let { path -> words.all { it in path } } }
        .sortedBy { if (it.name.lowercase().startsWith(words.first())) 0 else 1 }
}
