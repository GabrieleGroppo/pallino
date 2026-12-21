package me.pallino.ui.workspace

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.pallino.ui.AppIcons
import me.pallino.ui.ProfilePhotoImage
import me.pallino.ui.RoundIconButton
import me.pallino.ui.menu.SideMenuUiState
import me.pallino.ui.projects.ProjectIcons
import me.pallino.ui.spaces.SpaceShapes
import me.pallino.ui.theme.CodeFamily
import me.pallino.ui.theme.Ink
import me.pallino.ui.theme.PathInk
import me.pallino.ui.theme.WorkspaceInk
import me.pallino.ui.theme.ink
import me.pallino.ui.theme.main

/**
 * What a page of folders (Home, Spaces, Tasks, Notes, Focus, Timeline) does with its path bar and its +: [folders] are
 * the spaces and projects with what they hold, [onGo] opens a folder, [onSearch] Search, [onProfile] Profile and
 * [onAdd] Add.
 */
@Stable
class Workspace(
    val folders: SideMenuUiState,
    val onGo: (PathTarget) -> Unit,
    val onSearch: () -> Unit,
    val onAdd: () -> Unit,
    val onProfile: () -> Unit,
)

/**
 * The top of a page of folders, as a file manager has it: where the page is as a path ([crumbs] after ~, which is Home) in
 * a field as wide as the page, big, since it is the page's title too, in the colours of the space it is in. Each folder before the last is a tap away, as ~; a tap on
 * the page's own, or beside the path, goes to another by its name, and the magnifier searches from here. Nothing else takes room from it. It stays as the page scrolls.
 */
@Composable
fun PathBar(workspace: Workspace, crumbs: List<Crumb>, modifier: Modifier = Modifier) {
    var going by rememberSaveable { mutableStateOf(false) }
    val c = WorkspaceInk.path(crumbs.firstNotNullOfOrNull { it.space })
    PathFrame(
        c, modifier, onClick = { going = true }, onClickLabel = "Go to folder",
        beside = { RoundIconButton(AppIcons.Search, "Search", workspace.onSearch, size = 48.dp, iconSize = 22.dp, background = Color.Transparent, tint = Ink.Text) },
    ) {
        Segment(onClick = if (crumbs.isEmpty()) null else { { workspace.onGo(PathTarget.Home) } }, Modifier.semantics { contentDescription = "Home" }) {
            Prompt("~", if (crumbs.isEmpty()) c.text else c.quiet)
        }
        Slash(c)
        if (crumbs.isEmpty()) Text("Go to folder…", color = c.quiet, fontSize = 16.sp, maxLines = 1, modifier = Modifier.weight(1f).padding(start = 4.dp))
        else Crumbs(crumbs, c, workspace.onGo, Modifier.weight(1f))
    }
    if (going) GoToFolderSheet(
        workspace.folders, (crumbs.firstOrNull()?.target as? PathTarget.Overview)?.section,
        onGo = { going = false; workspace.onGo(it) }, onSearch = { going = false; workspace.onSearch() }, onDismiss = { going = false },
    )
}

/**
 * The bar at the top of a page, with one field as wide as it in the colours [c]: a path, from its ~, or Search's words,
 * from their >. The same in both, so that only what is in it changes from one to the other. [beside] is at its right.
 */
@Composable
fun PathFrame(
    c: PathInk, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, onClickLabel: String? = null,
    /** At the right of the field, not in it. */
    beside: (@Composable () -> Unit)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val shape = RoundedCornerShape(14.dp)
    Column(modifier.fillMaxWidth().background(WorkspaceInk.Toolbar).statusBarsPadding()) {
        Row(Modifier.padding(start = 12.dp, end = if (beside == null) 12.dp else 4.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier
                    .weight(1f)
                    .height(50.dp)
                    .clip(shape)
                    .background(c.field)
                    .border(1.dp, c.line, shape)
                    .then(if (onClick != null) Modifier.clickable(onClickLabel = onClickLabel, onClick = onClick) else Modifier)
                    .padding(start = 8.dp, end = if (beside == null) 3.dp else 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                content = content,
            )
            beside?.invoke()
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(WorkspaceInk.Line))
    }
}

/** What the field starts with, as a terminal does: ~ for a folder, > for a search. */
@Composable
fun Prompt(sign: String, color: Color) = Text(sign, color = color, fontSize = 24.sp, fontWeight = FontWeight.Bold, fontFamily = CodeFamily)

/**
 * The folders of the path, each with its slash. When they don't fit, the first ones make way, from the left, each with
 * its icon in place of its name; the page's own folder keeps its name, shortened if there is still no room for all of it.
 */
@Composable
private fun Crumbs(crumbs: List<Crumb>, c: PathInk, onGo: (PathTarget) -> Unit, modifier: Modifier) {
    val before = crumbs.dropLast(1)
    val text = rememberTextMeasurer()
    val base = LocalTextStyle.current
    val density = LocalDensity.current
    BoxWithConstraints(modifier) {
        val asIcons = remember(crumbs, maxWidth, base, density) {
            fun wide(words: String, style: TextStyle) = with(density) { text.measure(words, base.merge(style), maxLines = 1).size.width.toDp() }
            val slash = wide("/", SlashStyle) + SlashPadding * 2
            fun wide(crumb: Crumb, last: Boolean, named: Boolean = true): Dp {
                val icon = if (!named) PlaceTile else if (crumb.kind == CrumbKind.Section) 0.dp else CrumbIcon + CrumbGap
                return SegmentPadding * 2 + icon + (if (named) wide(crumb.label, crumbStyle(crumb, last)) else 0.dp) + if (last) 0.dp else slash
            }
            fun all(icons: Int) = before.withIndex().fold(wide(crumbs.last(), true)) { sum, (i, crumb) -> sum + wide(crumb, false, named = i >= icons) }
            (0..before.size).firstOrNull { all(it) <= maxWidth } ?: before.size
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            before.forEachIndexed { i, crumb ->
                CrumbView(crumb, false, c, { onGo(crumb.target) }, named = i >= asIcons)
                Slash(c)
            }
            CrumbView(crumbs.last(), true, c, null)
        }
    }
}

/** The sizes of the path's parts: what is drawn, and what says how much of it fits. */
private val SegmentPadding = 5.dp
private val SlashPadding = 1.dp
private val CrumbIcon = 18.dp
private val CrumbGap = 6.dp
private val PlaceTile = 24.dp
private val SlashStyle = TextStyle(fontSize = 20.sp)

private fun crumbStyle(crumb: Crumb, last: Boolean) = TextStyle(
    fontSize = if (last) 20.sp else 18.sp, fontWeight = if (last) FontWeight.Bold else FontWeight.Medium,
    fontFamily = if (crumb.kind == CrumbKind.Section) CodeFamily else null,
)

/** A part of the path: words, not a button to look at, but as tall as one to tap when it leads somewhere. */
@Composable
private fun Segment(onClick: (() -> Unit)?, modifier: Modifier = Modifier, label: String? = null, content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClickLabel = label, onClick = onClick) else Modifier)
            .semantics(mergeDescendants = true) {}
            .then(modifier)
            .heightIn(min = 44.dp)
            .padding(horizontal = SegmentPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(CrumbGap),
        content = content,
    )
}

@Composable
private fun Slash(c: PathInk) = Text("/", color = c.quiet.copy(alpha = 0.6f), style = SlashStyle, modifier = Modifier.padding(horizontal = SlashPadding))

/**
 * A folder of the path: one of Pallino's places in code letters, a space, Loose or a project with its icon. The [last] is
 * the page's title. Not [named], for want of room, it is its icon alone: a place in the tile it has in Go to folder.
 */
@Composable
private fun CrumbView(crumb: Crumb, last: Boolean, c: PathInk, onClick: (() -> Unit)?, named: Boolean = true) {
    val colour = if (last) c.text else c.quiet
    val semantics = if (last) Modifier.semantics { heading() } else if (named) Modifier else Modifier.semantics { contentDescription = crumb.label }
    Segment(onClick, semantics, "Open ${crumb.label}") {
        val icon = when (crumb.kind) {
            CrumbKind.Section -> null
            CrumbKind.Space -> crumb.space?.let { SpaceShapes.of(it.palette).fill }
            CrumbKind.Loose -> AppIcons.Inbox
            CrumbKind.Project -> ProjectIcons.of(crumb.icon)
        }
        if (icon != null) Icon(icon, null, tint = colour, modifier = Modifier.size(if (named) CrumbIcon else 22.dp))
        else if (!named) PlaceTile(crumb.target)
        if (named) Text(
            crumb.label, color = colour, style = LocalTextStyle.current.merge(crumbStyle(crumb, last)), maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The icon of one of Pallino's places, white on a small tile of its colour. */
@Composable
private fun PlaceTile(place: PathTarget) {
    val (icon, colour) = lookOf(place)
    Box(Modifier.size(PlaceTile).background(colour, RoundedCornerShape(7.dp)), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(15.dp))
    }
}

/** The user's photo, or their initials: Profile, from Home. */
@Composable
fun ProfileButton(initials: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClickLabel = "Open Profile", onClick = onClick)
            .semantics { contentDescription = "Profile" },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(38.dp).background(Ink.NeutralContainer, CircleShape), contentAlignment = Alignment.Center) {
            if (!ProfilePhotoImage(38.dp)) Text(initials, color = Ink.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/**
 * Every folder by its path, filtered by what is typed; Go opens the best match. Pallino's own places are tiles with their
 * icon and colour; the user's folders, below, are drawn as folders in their space's colour, so the two are never mixed.
 * The magnifier, or > typed first, searches instead ([onSearch]). The keyboard waits for a tap on the field: most of the
 * time a tile or a folder is what is wanted, and without it there is room for them.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GoToFolderSheet(
    folders: SideMenuUiState, from: WorkspaceSection?, onGo: (PathTarget) -> Unit, onSearch: () -> Unit, onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    // the folders of the page it is opened from; words that are in none of them look in the other's too
    val here = remember(folders, from) { folderPaths(folders, from) }
    val shown = remember(here, query) { here.matching(query).ifEmpty { folderPaths(folders).matching(query) } }
    val (places, own) = shown.partition { it.system }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Ink.Elevated) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(start = 20.dp, end = 20.dp, bottom = 16.dp)) {
            val shape = RoundedCornerShape(14.dp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.weight(1f).height(50.dp).clip(shape).background(Ink.Surface).border(1.dp, Ink.Outline, shape).padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("~/", color = Ink.Muted, fontSize = 18.sp, fontFamily = CodeFamily)
                    BasicTextField(
                        // > is where a search starts, wherever the bar has it or not
                        query, { if (it.trimStart().startsWith('>')) onSearch() else query = it },
                        singleLine = true,
                        textStyle = TextStyle(color = Ink.Text, fontSize = 18.sp, fontFamily = CodeFamily),
                        cursorBrush = SolidColor(Ink.Text),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(onGo = { shown.firstOrNull()?.let { onGo(it.target) } }),
                        modifier = Modifier.weight(1f).semantics { contentDescription = "Folder path" },
                        decorationBox = { inner ->
                            Box {
                                if (query.isEmpty()) Text("Go to folder…", color = Ink.Muted, fontSize = 17.sp, modifier = Modifier.padding(start = 6.dp))
                                inner()
                            }
                        },
                    )
                }
                RoundIconButton(AppIcons.Search, "Search instead", onSearch, size = 48.dp, iconSize = 22.dp, background = Color.Transparent, tint = Ink.Text)
            }
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 460.dp), contentPadding = PaddingValues(top = 4.dp, bottom = 8.dp)) {
                if (shown.isEmpty()) item {
                    Text("No folder by that name.", color = Ink.Muted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 16.dp))
                }
                fun places() {
                    if (places.isNotEmpty()) item(key = "places") {
                        SheetHead("Pallino")
                        Places(places, onGo)
                    }
                }
                fun own() {
                    if (own.isNotEmpty()) item(key = "own") { SheetHead("Your folders") }
                    items(own, key = { it.written }) { OwnFolder(it) { onGo(it.target) } }
                }
                // what Go opens is at the top
                if (shown.firstOrNull()?.system == false) { own(); places() } else { places(); own() }
            }
        }
    }
}

@Composable
private fun SheetHead(name: String) = Text(
    name, color = Ink.Muted, fontSize = 13.sp, fontWeight = FontWeight.Bold,
    modifier = Modifier.padding(top = 10.dp, bottom = 2.dp).semantics { heading() },
)

/** Pallino's places, three to a row: each its icon in a small tile of its colour, and its name in the path's letters. */
@Composable
private fun Places(places: List<FolderPath>, onGo: (PathTarget) -> Unit) {
    places.chunked(3).forEach { row ->
        Row(Modifier.fillMaxWidth()) {
            row.forEach { p ->
                Row(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(role = Role.Button) { onGo(p.target) }
                        .semantics(mergeDescendants = true) { contentDescription = p.written }
                        .height(42.dp)
                        .padding(horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PlaceTile(p.target)
                    Text(p.name.ifEmpty { "~" }, color = Ink.Text, fontSize = 13.sp, fontFamily = CodeFamily, maxLines = 1, softWrap = false)
                }
            }
            // the last row's as wide as the others
            repeat(3 - row.size) { Box(Modifier.weight(1f)) }
        }
    }
}

/** A folder of the user's: drawn in its space's colour with its icon, its name, and at the right the folders it is in. */
@Composable
private fun OwnFolder(f: FolderPath, onClick: () -> Unit) {
    val space = f.space ?: return
    val target = f.target as? PathTarget.Overview
    val icon = when {
        target?.project == null -> SpaceShapes.of(space.palette).fill
        f.icon == null -> AppIcons.Inbox
        else -> ProjectIcons.onFolder(f.icon)
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = f.written }
            .height(42.dp)
            // a space's own folders are a step inside it
            .padding(start = if (target?.project == null) 2.dp else 22.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        FolderGlyph(space.main, icon, size = 21.dp)
        Text(f.name, color = space.ink, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text(f.path.substringBeforeLast('/') + "/", color = Ink.Muted, fontSize = 11.5.sp, fontFamily = CodeFamily, maxLines = 1)
    }
}

/** The icon and the colour of one of Pallino's places. */
private fun lookOf(t: PathTarget): Pair<ImageVector, Color> = when (t) {
    PathTarget.Home -> AppIcons.Home to WorkspaceInk.HomeFolder
    PathTarget.Spaces -> AppIcons.Layers to WorkspaceInk.SpacesFolder
    PathTarget.Profile -> AppIcons.Person to WorkspaceInk.ProfileFolder
    PathTarget.Pomodoro -> AppIcons.TomatoOutline to WorkspaceInk.PomodoroFolder
    PathTarget.About -> AppIcons.Info to WorkspaceInk.AboutFolder
    is PathTarget.Overview -> when (t.section) {
        WorkspaceSection.Tasks -> AppIcons.ListCheck to WorkspaceInk.TasksFolder
        WorkspaceSection.Notes -> AppIcons.NoteDoc to WorkspaceInk.NotesFolder
        WorkspaceSection.Focus -> AppIcons.Focus to WorkspaceInk.FocusFolder
        WorkspaceSection.Timeline -> AppIcons.Timeline to WorkspaceInk.TimelineFolder
    }
}

/**
 * The + at the bottom right, over the page and above the navigation: Add, the quickest way to write something down, in
 * the theme's dark accent as on the web, with a soft shadow.
 */
@Composable
fun AddButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier
            .size(58.dp)
            .shadow(10.dp, shape)
            .clip(shape)
            .background(Ink.Accent)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "Add" },
        contentAlignment = Alignment.Center,
    ) {
        Icon(AppIcons.Plus, null, tint = Ink.OnAccent, modifier = Modifier.size(26.dp))
    }
}
