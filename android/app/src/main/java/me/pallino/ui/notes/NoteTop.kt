package me.pallino.ui.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.pallino.data.Project
import me.pallino.data.ProjectId
import me.pallino.data.Space
import me.pallino.data.SpaceId
import me.pallino.logic.projectSlug
import me.pallino.ui.AppIcons
import me.pallino.ui.pool.SpaceMark
import me.pallino.ui.pool.TopButton
import me.pallino.ui.theme.Ink
import me.pallino.ui.theme.container
import me.pallino.ui.theme.ink

/** One thing the menu of a note does; [apart]: with a line over it. */
internal class NoteMenuItem(val label: String, val icon: ImageVector, val danger: Boolean = false, val apart: Boolean = false, val run: () -> Unit)

/**
 * The top of a note's page: the way back, the space and the project it is in, whether it is locked, and its menu.
 */
@Composable
internal fun NoteTop(
    space: Space, spaces: List<Space>, projects: List<Project>, project: Project?, archived: Boolean, locked: Boolean, menu: () -> List<NoteMenuItem>,
    onBack: () -> Unit, onSpace: (SpaceId) -> Unit, onProject: (ProjectId?) -> Unit, onNewProject: () -> Unit, onLock: () -> Unit, onMenu: () -> Unit,
    openTasks: Int, onTasks: (() -> Unit)?,
) = Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
    TopButton(AppIcons.Back, "Back", onBack)
    Box(Modifier.weight(1f)) { NotePlace(space, spaces, projects, project, archived, onSpace, onProject, onNewProject) }
    if (onTasks != null) Row(
        Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClick = onTasks)
            .semantics { contentDescription = "Linked tasks"; stateDescription = "$openTasks open" }
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(AppIcons.TaskCircle, null, tint = space.ink, modifier = Modifier.size(20.dp))
        Text(openTasks.toString(), color = space.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
    TopButton(if (locked) AppIcons.Lock else AppIcons.Unlock, "Locked", onLock, on = locked, state = if (locked) "On" else "Off")
    Box {
        var open by remember { mutableStateOf(false) }
        TopButton(AppIcons.More, "More", { onMenu(); open = true })
        DropdownMenu(open, { open = false }, containerColor = Ink.Elevated, shape = RoundedCornerShape(16.dp)) {
            menu().forEach { m ->
                if (m.apart) HorizontalDivider(color = Ink.Line)
                DropdownMenuItem(
                    text = { Text(m.label, color = if (m.danger) Ink.Danger else Ink.Text, fontSize = 16.sp) },
                    leadingIcon = { Icon(m.icon, null, tint = if (m.danger) Ink.Danger else Ink.Muted, modifier = Modifier.size(20.dp)) },
                    onClick = { open = false; m.run() },
                )
            }
        }
    }
}

/** Where a note is: its project in the colours of its space, or the space. A tap has the spaces and the projects of this one, to change either. */
@Composable
private fun NotePlace(space: Space, spaces: List<Space>, projects: List<Project>, project: Project?, archived: Boolean, onSpace: (SpaceId) -> Unit, onProject: (ProjectId?) -> Unit, onNew: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    fun pick(change: () -> Unit) { open = false; change() }
    Row(
        Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable { open = true }
            .clearAndSetSemantics {
                role = Role.Button
                contentDescription = "Project: ${project?.let { "#" + projectSlug(it.name) } ?: "none"}, in ${space.name}" + if (archived) ". Archived" else ""
                onClick("Change") { open = true; true }
            }
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        SpaceMark(space, 16.dp)
        Text(
            project?.let { "#" + projectSlug(it.name) } ?: space.name, color = space.ink, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false).then(if (project == null) Modifier else Modifier.background(space.container, CircleShape).padding(horizontal = 12.dp, vertical = 7.dp)),
        )
        Icon(AppIcons.ChevronDown, null, tint = Ink.Muted, modifier = Modifier.size(18.dp))
        if (archived) Text("Archived", color = Ink.Muted, fontSize = 13.sp, maxLines = 1)
    }
    DropdownMenu(open, { open = false }, containerColor = Ink.Elevated, shape = RoundedCornerShape(16.dp)) {
        if (spaces.size > 1) {
            spaces.forEach { s -> PlaceItem(s.name, s.id == space.id, s.ink, mark = { SpaceMark(s, 18.dp) }) { pick { if (s.id != space.id) onSpace(s.id) } } }
            HorizontalDivider(color = Ink.Line)
        }
        if (projects.isNotEmpty()) PlaceItem("No project", project == null, Ink.Text) { pick { if (project != null) onProject(null) } }
        projects.forEach { p -> PlaceItem("#" + projectSlug(p.name), p.id == project?.id, space.ink) { pick { if (p.id != project?.id) onProject(p.id) } } }
        PlaceItem("New project", null, Ink.Text, mark = { Icon(AppIcons.Plus, null, tint = Ink.Muted, modifier = Modifier.size(20.dp)) }) { pick(onNew) }
    }
}

/** A space or a project to choose; [on]: where the note is, in its colour ([ink]), null for what isn't a choice. */
@Composable
private fun PlaceItem(label: String, on: Boolean?, ink: Color, mark: (@Composable () -> Unit)? = null, onClick: () -> Unit) = DropdownMenuItem(
    text = { Text(label, color = if (on == true) ink else Ink.Text, fontSize = 16.sp, fontWeight = if (on == true) FontWeight.Bold else null, maxLines = 1, overflow = TextOverflow.Ellipsis) },
    leadingIcon = mark, trailingIcon = if (on == true) ({ Icon(AppIcons.Check, null, tint = ink, modifier = Modifier.size(18.dp)) }) else null,
    onClick = onClick, modifier = if (on == null) Modifier else Modifier.semantics { selected = on },
)
