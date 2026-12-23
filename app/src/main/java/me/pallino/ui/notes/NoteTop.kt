package me.pallino.ui.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.pallino.data.Project
import me.pallino.data.ProjectId
import me.pallino.data.Space
import me.pallino.logic.notes.MAX_NOTE_PROJECTS
import me.pallino.logic.projectSlug
import me.pallino.ui.AppIcons
import me.pallino.ui.fadeScrollEdges
import me.pallino.ui.pool.SpaceMark
import me.pallino.ui.pool.TopButton
import me.pallino.ui.theme.Ink
import me.pallino.ui.theme.container
import me.pallino.ui.theme.ink

/** One thing the menu of a note does; [apart]: with a line over it. */
internal class NoteMenuItem(val label: String, val icon: ImageVector, val danger: Boolean = false, val apart: Boolean = false, val run: () -> Unit)

/**
 * The top of a note's page: the way back, the projects it is in, whether it is locked, and its menu.
 */
@Composable
internal fun NoteTop(
    space: Space, projects: List<Project>, inProjects: List<Project>, archived: Boolean, locked: Boolean, menu: () -> List<NoteMenuItem>,
    onBack: () -> Unit, onProject: (ProjectId) -> Unit, onNewProject: () -> Unit, onLock: () -> Unit, onMenu: () -> Unit,
    openTasks: Int, onTasks: (() -> Unit)?,
) = Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
    TopButton(AppIcons.Back, "Back", onBack)
    Box(Modifier.weight(1f)) { NoteProjects(space, projects, inProjects, archived, onProject, onNewProject) }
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

/** The projects a note is in, each a "#" in the space's colours: a tap has all of the space's, to put it in one more or take it off. */
@Composable
private fun NoteProjects(space: Space, projects: List<Project>, inProjects: List<Project>, archived: Boolean, onProject: (ProjectId) -> Unit, onNew: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()
    Row(
        Modifier
            .heightIn(min = 48.dp)
            .fadeScrollEdges(scroll)
            .horizontalScroll(scroll)
            .clip(RoundedCornerShape(16.dp))
            .clickable { open = true }
            .clearAndSetSemantics {
                role = Role.Button
                val names = inProjects.joinToString(", ") { "#" + projectSlug(it.name) }
                contentDescription = "Projects: ${names.ifEmpty { "none" }}, in ${space.name}" + if (archived) ". Archived" else ""
                onClick("Change") { open = true; true }
            }
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        SpaceMark(space, 16.dp)
        inProjects.forEach { Tag("#" + projectSlug(it.name), space) }
        if (inProjects.isEmpty()) Text("# Project", color = Ink.Muted, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        else if (inProjects.size < MAX_NOTE_PROJECTS) Icon(AppIcons.Plus, null, tint = Ink.Muted, modifier = Modifier.size(16.dp))
        if (archived) Text("Archived", color = Ink.Muted, fontSize = 13.sp, maxLines = 1)
    }
    // it stays open: a note can be in more than one
    DropdownMenu(open, { open = false }, containerColor = Ink.Elevated, shape = RoundedCornerShape(16.dp)) {
        projects.forEach { p ->
            val on = p in inProjects
            DropdownMenuItem(
                text = { Text("#" + projectSlug(p.name), color = if (on) space.ink else Ink.Text, fontSize = 16.sp, fontWeight = if (on) FontWeight.Bold else null) },
                trailingIcon = if (on) ({ Icon(AppIcons.Check, null, tint = space.ink, modifier = Modifier.size(18.dp)) }) else null,
                enabled = on || inProjects.size < MAX_NOTE_PROJECTS,
                onClick = { onProject(p.id) },
                modifier = Modifier.semantics { stateDescription = if (on) "The note is in it" else "The note isn’t in it" },
            )
        }
        if (projects.isNotEmpty()) HorizontalDivider(color = Ink.Line)
        DropdownMenuItem(
            text = { Text("New project", color = Ink.Text, fontSize = 16.sp) },
            leadingIcon = { Icon(AppIcons.Plus, null, tint = Ink.Muted, modifier = Modifier.size(20.dp)) },
            onClick = { open = false; onNew() },
        )
    }
}

@Composable
private fun Tag(label: String, space: Space) = Text(
    label, color = space.ink, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1,
    modifier = Modifier.background(space.container, CircleShape).padding(horizontal = 12.dp, vertical = 7.dp),
)
