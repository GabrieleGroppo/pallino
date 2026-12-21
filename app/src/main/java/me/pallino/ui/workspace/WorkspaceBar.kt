package me.pallino.ui.workspace

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.pallino.ui.AppIcons
import me.pallino.ui.ProfilePhotoImage
import me.pallino.ui.RoundIconButton
import me.pallino.ui.menu.SideMenuUiState
import me.pallino.ui.projects.ProjectIcons
import me.pallino.ui.spaces.SpaceIcon
import me.pallino.ui.theme.CodeFamily
import me.pallino.ui.theme.DisplayFamily
import me.pallino.ui.theme.Ink
import me.pallino.ui.theme.WorkspaceInk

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
 * The top of a page of folders, as the web's desktop has it: where the page is as a path ([crumbs] after ~, which is
 * Home), each folder a tap away, the pencil to go to another by its name, and the user's photo, for Profile. The path
 * has all the room there is: the page's own buttons are by its title, Search in the bar at the bottom. It stays as the
 * page scrolls.
 */
@Composable
fun PathBar(workspace: Workspace, crumbs: List<Crumb>, modifier: Modifier = Modifier) {
    var going by rememberSaveable { mutableStateOf(false) }
    Column(modifier.fillMaxWidth().background(WorkspaceInk.Toolbar).statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().height(56.dp).padding(start = 12.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            PathField(crumbs, workspace.onGo, onEdit = { going = true }, Modifier.weight(1f))
            Avatar(workspace.folders.initials, workspace.onProfile)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(WorkspaceInk.Line))
    }
    if (going) GoToFolderSheet(workspace.folders, onGo = { going = false; workspace.onGo(it) }, onDismiss = { going = false })
}

/** The path itself, in a field: ~, then each folder; the last one is the page. */
@Composable
private fun PathField(crumbs: List<Crumb>, onGo: (PathTarget) -> Unit, onEdit: () -> Unit, modifier: Modifier) {
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier
            .height(40.dp)
            .clip(shape)
            .background(Ink.Surface)
            .border(1.dp, WorkspaceInk.Line, shape)
            .clickable(onClickLabel = "Go to folder", onClick = onEdit)
            .padding(start = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .clickable(role = Role.Button, onClick = { onGo(PathTarget.Home) })
                    .semantics { contentDescription = "Home" }
                    .padding(2.dp)
                    .size(24.dp)
                    .background(Ink.Text, RoundedCornerShape(6.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text("~", color = Ink.Surface, fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = CodeFamily)
            }
            Slash()
            if (crumbs.isEmpty()) Text("Go to folder…", color = Ink.Muted, fontSize = 14.sp, maxLines = 1)
            else Crumbs(crumbs, onGo, Modifier.weight(1f))
        }
        RoundIconButton(AppIcons.Edit, "Go to folder", onEdit, size = 36.dp, iconSize = 16.dp, background = Color.Transparent, tint = Ink.Muted)
    }
}

/**
 * The folders of the path, each with its slash. When they don't fit, the first ones make way for "…" on the left,
 * which leads to the nearest of them; the page's own folder is always there, shortened if it is long on its own.
 */
@Composable
private fun Crumbs(crumbs: List<Crumb>, onGo: (PathTarget) -> Unit, modifier: Modifier) {
    SubcomposeLayout(modifier) { constraints ->
        val max = constraints.maxWidth
        val free = constraints.copy(minWidth = 0, maxWidth = Constraints.Infinity)
        val dotsWidth = subcompose("probe") { Dots(null, emptyList(), onGo) }.first().measure(free).width
        val before = crumbs.dropLast(1)
        val shown = subcompose("before") {
            before.forEach { c -> Row(verticalAlignment = Alignment.CenterVertically) { CrumbView(c, false, onClick = { onGo(c.target) }); Slash() } }
        }.map { it.measure(free) }
        val room = (if (before.isEmpty()) max else max - dotsWidth).coerceAtLeast(0)
        val page = subcompose("page") {
            Row(verticalAlignment = Alignment.CenterVertically) { CrumbView(crumbs.last(), true, null, Modifier.weight(1f, fill = false)); Slash() }
        }.first().measure(constraints.copy(minWidth = 0, maxWidth = room))
        // as few hidden as the room allows, from the left
        var hidden = 0
        while (hidden < shown.size && (if (hidden == 0) 0 else dotsWidth) + shown.drop(hidden).sumOf { it.width } + page.width > max) hidden++
        val dots = if (hidden == 0) null else subcompose("dots") { Dots(before[hidden - 1], before.take(hidden), onGo) }.first().measure(free)
        val height = (shown.map { it.height } + page.height + (dots?.height ?: 0)).max()
        val width = (dots?.width ?: 0) + shown.drop(hidden).sumOf { it.width } + page.width
        layout(constraints.constrainWidth(width), constraints.constrainHeight(height)) {
            var x = 0
            dots?.let { it.placeRelative(x, (height - it.height) / 2); x += it.width }
            shown.drop(hidden).forEach { it.placeRelative(x, (height - it.height) / 2); x += it.width }
            page.placeRelative(x, (height - page.height) / 2)
        }
    }
}

/** "…" for the folders of the path with no room ([hidden]), leading to the nearest of them ([to]). */
@Composable
private fun Dots(to: Crumb?, hidden: List<Crumb>, onGo: (PathTarget) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            "…", color = Ink.Muted, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1,
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .then(
                    if (to == null) Modifier
                    else Modifier
                        .clickable(role = Role.Button, onClickLabel = "Open ${to.label}") { onGo(to.target) }
                        .semantics { contentDescription = hidden.joinToString(" / ") { it.label } },
                )
                .padding(horizontal = 6.dp, vertical = 6.dp),
        )
        Slash()
    }
}

@Composable
private fun Slash() = Text("/", color = Ink.Faint, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 3.dp))

/** A folder of the path: a section in code letters, a space with its icon, Loose or a project with theirs. */
@Composable
private fun CrumbView(c: Crumb, last: Boolean, onClick: (() -> Unit)?, modifier: Modifier = Modifier) {
    val colour = if (last) Ink.Text else Ink.Muted
    Row(
        modifier
            .clip(RoundedCornerShape(6.dp))
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClickLabel = "Open ${c.label}", onClick = onClick) else Modifier)
            .semantics(mergeDescendants = true) { if (last) heading() }
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        when (c.kind) {
            CrumbKind.Section -> Text(
                c.label, color = colour, fontSize = 13.5.sp, fontFamily = CodeFamily,
                fontWeight = if (last) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            else -> {
                when (c.kind) {
                    CrumbKind.Space -> c.space?.let { SpaceIcon(it, on = false, WorkspaceInk.header, size = 15.dp, quiet = true) }
                    CrumbKind.Loose -> Icon(AppIcons.Inbox, null, tint = colour, modifier = Modifier.size(15.dp))
                    else -> Icon(ProjectIcons.of(c.icon), null, tint = colour, modifier = Modifier.size(15.dp))
                }
                Text(
                    c.label, color = colour, fontSize = 14.sp, fontWeight = if (last) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** The user's photo, or their initials: Profile. */
@Composable
private fun Avatar(initials: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(40.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClickLabel = "Open Profile", onClick = onClick)
            .semantics { contentDescription = "Profile" },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(34.dp).background(Ink.Chip, CircleShape), contentAlignment = Alignment.Center) {
            if (!ProfilePhotoImage(34.dp)) Text(initials, color = Ink.Text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/** Every folder by its path, filtered by what is typed: Go opens the first one. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GoToFolderSheet(folders: SideMenuUiState, onGo: (PathTarget) -> Unit, onDismiss: () -> Unit) {
    var query by remember { mutableStateOf("") }
    val all = remember(folders) { folderPaths(folders) }
    val shown = remember(all, query) { all.matching(query) }
    val focus = remember { FocusRequester() }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Ink.Elevated) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(start = 20.dp, end = 20.dp, bottom = 16.dp)) {
            Text("Go to folder", color = Ink.Text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 12.dp))
            val shape = RoundedCornerShape(10.dp)
            Row(
                Modifier.fillMaxWidth().height(48.dp).clip(shape).background(Ink.Surface).border(1.dp, Ink.Outline, shape).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("~/", color = Ink.Muted, fontSize = 15.sp, fontFamily = CodeFamily)
                BasicTextField(
                    query, { query = it },
                    singleLine = true,
                    textStyle = TextStyle(color = Ink.Text, fontSize = 15.sp, fontFamily = CodeFamily),
                    cursorBrush = SolidColor(Ink.Text),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { shown.firstOrNull()?.let { onGo(it.target) } }),
                    modifier = Modifier.weight(1f).focusRequester(focus).semantics { contentDescription = "Folder path" },
                )
            }
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp).padding(top = 8.dp)) {
                if (shown.isEmpty()) item {
                    Text("No folder by that name.", color = Ink.Muted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 16.dp))
                }
                items(shown, key = { it.written }) { f ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(role = Role.Button) { onGo(f.target) }
                            .heightIn(min = 48.dp)
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(iconOf(f.target), null, tint = Ink.Muted, modifier = Modifier.size(18.dp))
                        Text(f.written, color = Ink.Text, fontSize = 14.sp, fontFamily = CodeFamily, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
}

private fun iconOf(t: PathTarget): ImageVector = when (t) {
    PathTarget.Home -> AppIcons.Home
    PathTarget.Spaces -> AppIcons.Layers
    is PathTarget.Overview -> when {
        t.space != null -> AppIcons.Folder
        t.section == WorkspaceSection.Tasks -> AppIcons.ListCheck
        t.section == WorkspaceSection.Notes -> AppIcons.NoteDoc
        t.section == WorkspaceSection.Focus -> AppIcons.Focus
        else -> AppIcons.Timeline
    }
}

/**
 * The name of a page of folders, big, in the serif of the titles, with what it holds under it ([subtitle]); [lead] before
 * it (a space's icon), the page's own [actions] after it.
 */
@Composable
fun WorkspaceTitle(
    title: String, subtitle: String, modifier: Modifier = Modifier,
    lead: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 18.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                lead?.invoke()
                Text(
                    title, color = Ink.Text, fontSize = 34.sp, lineHeight = 38.sp, fontWeight = FontWeight.SemiBold,
                    fontFamily = DisplayFamily, letterSpacing = (-0.8).sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { heading() },
                )
            }
            if (subtitle.isNotEmpty()) Text(subtitle, color = Ink.Muted, fontSize = 14.sp, modifier = Modifier.padding(top = 2.dp))
        }
        actions()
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
