package me.pallino.ui.workspace

import androidx.compose.ui.graphics.vector.ImageVector
import me.pallino.data.Space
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

/** What is drawn on the folder of a [space], or in it of a [project] (its [icon]) or Loose. */
fun folderIcon(space: Space, project: String?, icon: String?): ImageVector? = when (project) {
    null -> SpaceShapes.of(space.palette).fill
    NO_PROJECT -> AppIcons.Inbox
    else -> ProjectIcons.onFolder(icon.orEmpty())
}

/**
 * The folders inside the one an overview of [section] shows (Tasks and Notes: the others have none): with all the
 * spaces, the spaces; in a space, Loose and its projects; in one of these ([project]) none, as on the web.
 */
fun overviewFolders(section: WorkspaceSection, folders: SideMenuUiState, space: SpaceId?, project: String?): List<FolderItem> {
    if (!section.hasFolders || project != null) return emptyList()
    if (space == null) return folders.spaces.map { s ->
        FolderItem(
            key = s.space.id.value, name = s.space.name, detail = folderDetail(section, s.count), color = s.space.main,
            icon = SpaceShapes.of(s.space.palette).fill, target = PathTarget.Overview(section, s.space.id),
            count = s.count.of(section.counts),
        )
    }
    val s = folders.spaces.firstOrNull { it.space.id == space } ?: return emptyList()
    return listOf(
        FolderItem(
            key = NO_PROJECT, name = LOOSE_FOLDER, detail = folderDetail(section, s.inbox), color = s.space.main,
            icon = AppIcons.Inbox, target = PathTarget.Overview(section, space, NO_PROJECT),
            count = s.inbox.of(section.counts),
        ),
    ) + s.projects.map { p ->
        val id = p.project.id.value
        FolderItem(
            key = id, name = p.project.name, detail = folderDetail(section, p.count), color = s.space.main,
            icon = ProjectIcons.onFolder(p.project.icon), target = PathTarget.Overview(section, space, id),
            count = p.count.of(section.counts),
        )
    }
}
