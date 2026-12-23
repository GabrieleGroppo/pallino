package me.pallino.ui.workspace

import me.pallino.data.Project
import me.pallino.data.Space
import me.pallino.data.SpaceId
import me.pallino.logic.NO_PROJECT
import me.pallino.ui.menu.MenuSection
import me.pallino.ui.menu.SideMenuUiState

/*
 * Where a page is, as a path of folders, as on the web's desktop: ~ is Home, then the section (tasks, notes, focus,
 * timeline) and, in Tasks and Notes, the space and the project. The spaces and projects are the side menu's
 * ([SideMenuUiState]): what is shown in a folder is still chosen with SettingsRepository.showInOverviews, for both.
 */

/** The overviews, as the path names them. */
enum class WorkspaceSection(val key: String, val label: String) {
    Tasks("tasks", "Tasks"), Notes("notes", "Notes"), Focus("focus", "Focus"), Timeline("timeline", "Timeline");

    /** What its folders count: notes in Notes, open tasks elsewhere. */
    val counts: MenuSection
        get() = when (this) {
            Notes -> MenuSection.Notes
            Timeline -> MenuSection.Timeline
            Tasks, Focus -> MenuSection.Tasks
        }

    /** It holds the spaces and their projects as folders. Focus and Timeline are free, for now: every space, always. */
    val hasFolders: Boolean get() = this == Tasks || this == Notes
}

/** Where a folder of the path leads. */
sealed interface PathTarget {
    /** ~: Home. */
    data object Home : PathTarget
    /** ~/spaces: every space, to open or set up. */
    data object Spaces : PathTarget
    /** ~/profile: the user, the settings and the data. */
    data object Profile : PathTarget
    /** ~/connections: what other programs act for the user with. */
    data object Connections : PathTarget
    /** ~/search: the tasks and notes by their words. */
    data object Search : PathTarget
    /** ~/about: Pallino's version and what it keeps, over the page. */
    data object About : PathTarget
    /** An overview showing [space] (null: all of them) and in it [project] (an id, [NO_PROJECT] for Loose, null: all). */
    data class Overview(val section: WorkspaceSection, val space: SpaceId? = null, val project: String? = null) : PathTarget
}

/** The name of a space's folder of what is in none of its projects, as on the web: Loose. */
const val LOOSE_FOLDER = "Loose"

/** One folder of the path bar after ~, what it shows ([label], with the [space]'s icon or the project's [icon]) and where it leads. */
data class Crumb(val label: String, val target: PathTarget, val kind: CrumbKind, val space: Space? = null, val icon: String = "")

enum class CrumbKind { Section, Space, Loose, Project }

/**
 * The path of an overview of [section]: the section, then the [space] shown, then its [project] or its Loose folder
 * ([loose]); Focus and Timeline, which show every space, the section only.
 */
fun crumbs(section: WorkspaceSection, space: Space? = null, project: Project? = null, loose: Boolean = false): List<Crumb> = buildList {
    add(Crumb(section.key, PathTarget.Overview(section), CrumbKind.Section))
    if (space == null || !section.hasFolders) return@buildList
    add(Crumb(space.name, PathTarget.Overview(section, space.id), CrumbKind.Space, space = space))
    if (loose) add(Crumb(LOOSE_FOLDER, PathTarget.Overview(section, space.id, NO_PROJECT), CrumbKind.Loose))
    else if (project != null) add(Crumb(project.name, PathTarget.Overview(section, space.id, project.id.value), CrumbKind.Project, icon = project.icon))
}

/**
 * A folder Go to folder offers: its [path] after ~ ("tasks/University/Thesis") and where it leads. One of the user's own
 * is in a [space], with the [icon] of its project; the others are Pallino's places ([system]).
 */
data class FolderPath(val path: String, val target: PathTarget, val space: Space? = null, val icon: String? = null) {
    val system: Boolean get() = space == null
    val name: String get() = path.substringAfterLast('/')

    /** As the path bar writes it: "~/tasks/University/". */
    val written: String get() = if (path.isEmpty()) "~/" else "~/$path/"
}

/**
 * Every folder there is: Pallino's places (Home, each section, Spaces, Search, Profile, Connections, About), then the user's, the spaces with their
 * Loose folder and projects, in Tasks and in Notes; from one of the two ([from]), only its own.
 */
fun folderPaths(folders: SideMenuUiState, from: WorkspaceSection? = null): List<FolderPath> = buildList {
    add(FolderPath("", PathTarget.Home))
    WorkspaceSection.entries.forEach { add(FolderPath(it.key, PathTarget.Overview(it))) }
    add(FolderPath("spaces", PathTarget.Spaces))
    add(FolderPath("search", PathTarget.Search))
    add(FolderPath("profile", PathTarget.Profile))
    add(FolderPath("connections", PathTarget.Connections))
    add(FolderPath("about", PathTarget.About))
    WorkspaceSection.entries.filter { it.hasFolders && (it == from || from?.hasFolders != true) }.forEach { section ->
        folders.spaces.forEach { s ->
            val at = "${section.key}/${s.space.name}"
            add(FolderPath(at, PathTarget.Overview(section, s.space.id), s.space))
            add(FolderPath("$at/$LOOSE_FOLDER", PathTarget.Overview(section, s.space.id, NO_PROJECT), s.space))
            s.projects.forEach { p ->
                add(FolderPath("$at/${p.project.name}", PathTarget.Overview(section, s.space.id, p.project.id.value), s.space, p.project.icon))
            }
        }
    }
}

/**
 * The folders written in [query], as typed in Go to folder: "~/tasks/uni" or "uni thesis". Every word, between slashes
 * or spaces, is somewhere in the path, case ignored; the ones the query starts are first, then the shallower ones.
 */
fun List<FolderPath>.matching(query: String): List<FolderPath> {
    val q = query.trim().removePrefix("~").trim('/', ' ').lowercase()
    if (q.isEmpty()) return this
    val words = q.split('/', ' ').filter { it.isNotBlank() }
    return filter { f -> f.path.lowercase().let { p -> words.all { it in p } } }
        .sortedWith(compareBy({ if (it.path.lowercase().startsWith(q)) 0 else 1 }, { it.path.count { c -> c == '/' } }))
}
