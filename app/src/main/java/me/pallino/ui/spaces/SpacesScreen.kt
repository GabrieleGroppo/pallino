package me.pallino.ui.spaces

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.pallino.data.NavigationPreferences
import me.pallino.data.SpaceId
import me.pallino.ui.AppIcons
import me.pallino.ui.BottomNav
import me.pallino.ui.NavTab
import me.pallino.ui.RoundIconButton
import me.pallino.ui.common.DragHandle
import me.pallino.ui.common.ReorderableColumn
import me.pallino.ui.menu.MenuSpace
import me.pallino.ui.theme.Ink
import me.pallino.ui.theme.WorkspaceInk
import me.pallino.ui.theme.main
import me.pallino.ui.workspace.Crumb
import me.pallino.ui.workspace.CrumbKind
import me.pallino.ui.workspace.FolderGlyph
import me.pallino.ui.workspace.PathBar
import me.pallino.ui.workspace.PathTarget
import me.pallino.ui.workspace.Workspace
import me.pallino.ui.workspace.WorkspaceSection
import me.pallino.ui.pool.notesAndTags

/** The room between two spaces of the list. */
private val Gap = 10.dp

/**
 * Spaces, ~/spaces in the path: every space with what it holds. A tap opens it in Tasks, the gear its settings; the
 * handle at the right drags it to another place ([onMove], the order of the folders and of the dots on Add), as do the
 * Move up and Move down actions of a screen reader.
 */
@Composable
fun SpacesScreen(
    workspace: Workspace,
    navigation: NavigationPreferences,
    onNav: (NavTab) -> Unit,
    onMove: (from: Int, to: Int) -> Unit,
    onOpenSettings: (SpaceId) -> Unit,
    onNewSpace: () -> Unit,
) {
    val spaces = workspace.folders.spaces
    val byId = spaces.associateBy { it.space.id }

    Column(Modifier.fillMaxSize().background(WorkspaceInk.Page)) {
        PathBar(workspace, listOf(Crumb("spaces", PathTarget.Spaces, CrumbKind.Section)))
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 16.dp, bottom = 24.dp)) {
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(Gap)) {
                ReorderableColumn(spaces.map { it.space.id }, onMove, gap = Gap) { id, modifier, handle ->
                    byId[id]?.let { s ->
                        SpaceRow(
                            s, modifier, onOpen = { workspace.onGo(PathTarget.Overview(WorkspaceSection.Tasks, id)) },
                            onSettings = { onOpenSettings(id) }, handle,
                        )
                    }
                }
                NewSpaceRow(onNewSpace)
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(WorkspaceInk.Line))
        BottomNav(
            preferences = navigation, selected = NavTab.Spaces, activeBg = Ink.NeutralContainer, activeFg = Ink.Text,
            onSelect = onNav, modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** After the spaces, the one that isn't there yet. */
@Composable
private fun NewSpaceRow(onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .border(1.dp, WorkspaceInk.Line, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 64.dp)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        FolderGlyph(WorkspaceInk.SpacesFolder, AppIcons.Plus)
        Text("New space", color = Ink.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** A space of the list: its shape, name and what it holds, its settings, and the handle to drag it by. */
@Composable
private fun SpaceRow(s: MenuSpace, modifier: Modifier, onOpen: () -> Unit, onSettings: () -> Unit, handle: Modifier) {
    val shape = RoundedCornerShape(12.dp)
    val tasks = s.count.tasks
    val notes = s.count.notes
    Row(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(lerp(WorkspaceInk.Page, s.space.main, 0.06f))
            .border(1.dp, lerp(WorkspaceInk.Line, s.space.main, 0.18f), shape),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier
                .weight(1f)
                .clickable(role = Role.Button, onClickLabel = "Open ${s.space.name} in Tasks", onClick = onOpen)
                .heightIn(min = 64.dp)
                .padding(start = 12.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FolderGlyph(s.space.main, SpaceShapes.of(s.space.palette).fill)
            Column(Modifier.weight(1f)) {
                Text(s.space.name, color = Ink.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "$tasks open ${if (tasks == 1) "task" else "tasks"}" + (if (notesAndTags) " · $notes ${if (notes == 1) "note" else "notes"}" else "") +
                        if (s.projects.isNotEmpty()) " · ${s.projects.size} proj." else "",
                    color = Ink.Muted, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        RoundIconButton(AppIcons.Settings, "${s.space.name} settings", onSettings, size = 44.dp, iconSize = 20.dp, background = androidx.compose.ui.graphics.Color.Transparent, tint = Ink.Muted)
        DragHandle(s.space.name, handle)
    }
}
