package me.pallino.ui.spaces

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import me.pallino.data.NavigationPreferences
import me.pallino.data.SpaceId
import me.pallino.ui.AppIcons
import me.pallino.ui.BottomNav
import me.pallino.ui.NavTab
import me.pallino.ui.RoundIconButton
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
    val ids = spaces.map { it.space.id }
    // the order shown: the spaces' own, or while one is dragged, where it has got to. One state for as long as the page
    // is there, since the handles' gestures outlive a change of the spaces
    var order by remember { mutableStateOf(ids) }
    var dragged by remember { mutableStateOf<SpaceId?>(null) }
    var from by remember { mutableIntStateOf(-1) }
    var offset by remember { mutableFloatStateOf(0f) }
    val heights = remember { mutableStateMapOf<SpaceId, Int>() }
    val gap = with(LocalDensity.current) { Gap.toPx() }
    val current by rememberUpdatedState(ids)
    val move by rememberUpdatedState(onMove)
    LaunchedEffect(ids) {
        order = ids
        dragged = null
        offset = 0f
    }

    Column(Modifier.fillMaxSize().background(WorkspaceInk.Page)) {
        PathBar(workspace, listOf(Crumb("spaces", PathTarget.Spaces, CrumbKind.Section)))
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 16.dp, bottom = 24.dp)) {
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(Gap)) {
                order.forEachIndexed { i, id ->
                    val s = byId[id] ?: return@forEachIndexed
                    val lifted = dragged == id
                    // the row moves with its space, and the finger stays on its handle: let go, it would pull the page down
                    key(id) { SpaceRow(
                        s,
                        modifier = Modifier
                            .zIndex(if (lifted) 1f else 0f)
                            .graphicsLayer { translationY = if (lifted) offset else 0f }
                            .then(if (lifted) Modifier.shadow(8.dp, RoundedCornerShape(12.dp)) else Modifier)
                            .onSizeChanged { heights[id] = it.height }
                            .semantics {
                                customActions = buildList {
                                    if (i > 0) add(CustomAccessibilityAction("Move up") { move(i, i - 1); true })
                                    if (i < order.lastIndex) add(CustomAccessibilityAction("Move down") { move(i, i + 1); true })
                                }
                            },
                        onOpen = { workspace.onGo(PathTarget.Overview(WorkspaceSection.Tasks, id)) },
                        onSettings = { onOpenSettings(id) },
                        handle = Modifier.pointerInput(id) {
                            detectDragGestures(
                                onDragStart = {
                                    dragged = id
                                    from = order.indexOf(id)
                                    offset = 0f
                                },
                                onDrag = { change, amount ->
                                    change.consume()
                                    if (dragged != id) return@detectDragGestures
                                    offset += amount.y
                                    val at = order.indexOf(id)
                                    // past half of the space below or above, the two change places
                                    val below = order.getOrNull(at + 1)?.let { heights[it] }
                                    val above = order.getOrNull(at - 1)?.let { heights[it] }
                                    if (below != null && offset > below / 2f) {
                                        order = order.toMutableList().apply { add(at + 1, removeAt(at)) }
                                        offset -= below + gap
                                    } else if (above != null && offset < -above / 2f) {
                                        order = order.toMutableList().apply { add(at - 1, removeAt(at)) }
                                        offset += above + gap
                                    }
                                },
                                onDragEnd = {
                                    val to = order.indexOf(id)
                                    if (dragged == id && from >= 0 && to >= 0 && to != from) move(from, to)
                                    dragged = null
                                    offset = 0f
                                },
                                onDragCancel = {
                                    order = current
                                    dragged = null
                                    offset = 0f
                                },
                            )
                        },
                    ) }
                }
                NewSpaceRow(onNewSpace)
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(WorkspaceInk.Line))
        BottomNav(
            preferences = navigation, selected = null, activeBg = Ink.NeutralContainer, activeFg = Ink.Text,
            onSelect = onNav, modifier = Modifier.fillMaxWidth(), onSearch = workspace.onSearch,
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

/** A space of the list: its folder, name and what it holds, its settings, and the handle to drag it by. */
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
                    "$tasks open ${if (tasks == 1) "task" else "tasks"} · $notes ${if (notes == 1) "note" else "notes"}" +
                        if (s.projects.isNotEmpty()) " · ${s.projects.size} proj." else "",
                    color = Ink.Muted, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        RoundIconButton(AppIcons.Settings, "${s.space.name} settings", onSettings, size = 44.dp, iconSize = 20.dp, background = androidx.compose.ui.graphics.Color.Transparent, tint = Ink.Muted)
        Box(
            handle
                .size(width = 44.dp, height = 56.dp)
                .semantics { contentDescription = "Drag ${s.space.name} to move it" },
            contentAlignment = Alignment.Center,
        ) {
            Icon(AppIcons.Grip, null, tint = Ink.Muted, modifier = Modifier.size(20.dp))
        }
    }
}
