package me.pallino.ui.workspace

import me.pallino.data.SpaceId
import me.pallino.logic.NO_PROJECT
import me.pallino.ui.AppIcons
import me.pallino.ui.menu.MenuCount
import me.pallino.ui.menu.SideMenuUiState
import me.pallino.ui.projects.ProjectIcons
import me.pallino.ui.spaces.SpaceShapes
import me.pallino.ui.theme.main

/** What a folder of [section] holds, in words: "3 open tasks", "1 note". */
fun folderDetail(section: WorkspaceSection, count: MenuCount): String {
    val n = count.of(section.counts)
    return if (section == WorkspaceSection.Notes) "$n ${if (n == 1) "note" else "notes"}"
    else "$n open ${if (n == 1) "task" else "tasks"}"
}

/**
 * The folders an overview of [section] shows under its title (Tasks and Notes: the others have none): with all the
 * spaces, the spaces; in a space, Loose and its projects, the one shown ([project]) chosen: tapping it again goes back
 * to the whole space.
 */
fun overviewFolders(section: WorkspaceSection, folders: SideMenuUiState, space: SpaceId?, project: String?): List<FolderItem> {
    if (!section.hasFolders) return emptyList()
    if (space == null) return folders.spaces.map { s ->
        FolderItem(
            key = s.space.id.value, name = s.space.name, detail = folderDetail(section, s.count), color = s.space.main,
            icon = SpaceShapes.of(s.space.palette).fill, target = PathTarget.Overview(section, s.space.id),
        )
    }
    val s = folders.spaces.firstOrNull { it.space.id == space } ?: return emptyList()
    fun target(id: String) = if (project == id) PathTarget.Overview(section, space) else PathTarget.Overview(section, space, id)
    return listOf(
        FolderItem(
            key = NO_PROJECT, name = LOOSE_FOLDER, detail = folderDetail(section, s.inbox), color = s.space.main,
            icon = AppIcons.Inbox, target = target(NO_PROJECT), selected = project == NO_PROJECT,
        ),
    ) + s.projects.map { p ->
        val id = p.project.id.value
        FolderItem(
            key = id, name = p.project.name, detail = folderDetail(section, p.count), color = s.space.main,
            icon = ProjectIcons.of(p.project), target = target(id), selected = project == id,
        )
    }
}
