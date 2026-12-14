package com.gabriele.pallino.ui.menu

import com.gabriele.pallino.ui.projects.ProjectIcons
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.logic.NO_PROJECT
import com.gabriele.pallino.ui.AppIcons
import com.gabriele.pallino.ui.PallinoLogo
import com.gabriele.pallino.ui.PallinoWordmark
import com.gabriele.pallino.ui.ProfilePhotoImage
import com.gabriele.pallino.ui.RoundIconButton
import com.gabriele.pallino.ui.spaces.AllSpacesIcon
import com.gabriele.pallino.ui.spaces.SpaceIcon
import com.gabriele.pallino.ui.spaces.allSpacesBackground
import com.gabriele.pallino.data.settings.ColourMode
import com.gabriele.pallino.ui.theme.Appearance
import com.gabriele.pallino.ui.theme.Brand
import com.gabriele.pallino.ui.theme.Header
import com.gabriele.pallino.ui.theme.Ink
import com.gabriele.pallino.ui.theme.HeaderSizes
import com.gabriele.pallino.ui.theme.NeutralMenuHeader
import com.gabriele.pallino.ui.theme.menuHeader

/* The side menu, as the web app has it on a phone: the spaces and their projects at the left, ☰ to open it. */

/** The side menu ([SideMenuViewModel]); the lifecycle boundary. Counts what [section] shows. */
@Composable
fun SideMenuRoute(
    viewModel: SideMenuViewModel,
    section: MenuSection,
    onClose: () -> Unit,
    onOpenProfile: () -> Unit,
    onManageSpaces: () -> Unit,
    onNewSpace: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    SideMenuSheet(state, section, viewModel::onAction, onClose, onOpenProfile, onManageSpaces, onNewSpace)
}

/**
 * The menu itself, in the colour of the space shown: All spaces, then each space with its Inbox and projects (a space
 * folds away with its arrow), and who the user is at the bottom, with Profile. A choice closes it.
 */
@Composable
fun SideMenuSheet(
    state: SideMenuUiState,
    section: MenuSection,
    onAction: (SideMenuAction) -> Unit,
    onClose: () -> Unit,
    onOpenProfile: () -> Unit,
    onManageSpaces: () -> Unit,
    onNewSpace: () -> Unit,
) {
    // the colour of what is shown only in extra high colour: in low and high colour the menu is on the grey
    val quiet = Appearance.colour != ColourMode.Extra
    val shown = state.spaces.firstOrNull { it.space.id == state.space }?.space
    val h = shown?.menuHeader ?: NeutralMenuHeader
    // all the spaces, in extra high colour: their colours, as behind the header of the page (never Material You's colour)
    val spectrum = if (shown == null && !quiet) allSpacesBackground(state.spaces.map { it.space }) else null
    val chosen = if (quiet) h.fill else Color.White.copy(alpha = 0.16f)
    val project = state.project(section)
    // the spaces folded away, as the menu was left: the app closed since or not
    val closed = state.folded
    var aboutOpen by rememberSaveable { mutableStateOf(false) }
    if (aboutOpen) PallinoInfoSheet(state.counts) { aboutOpen = false }
    fun pick(space: SpaceId?, project: String? = null) {
        onAction(SideMenuAction.Picked(space, project))
        onClose()
    }

    Column(
        Modifier
            .fillMaxHeight()
            .widthIn(max = 328.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp))
            .then(if (spectrum != null) Modifier.background(spectrum) else Modifier.background(h.bg))
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(Modifier.padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            // the logo opens what Pallino is: its version and how much it keeps
            Row(
                Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(role = Role.Button, onClickLabel = "About Pallino") { aboutOpen = true }
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PallinoLogo(size = 36.dp)
                PallinoWordmark(
                    color = if (quiet && !Appearance.dark) Brand.Brown else Color.White,
                    dotColor = if (quiet) Brand.Beige else Color.White,
                    modifier = Modifier.height(26.dp),
                )
            }
            Spacer(Modifier.weight(1f))
            RoundIconButton(AppIcons.Close, "Close the menu", onClose, iconSize = 22.dp, background = Color.Transparent, tint = h.fg)
        }
        Row(Modifier.padding(start = 24.dp, end = 12.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Spaces", color = h.fg.copy(alpha = 0.75f), fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            RoundIconButton(AppIcons.Edit, "Manage spaces", onManageSpaces, size = 40.dp, iconSize = 18.dp, background = Color.Transparent, tint = h.fg)
            RoundIconButton(AppIcons.Plus, "New space", onNewSpace, size = 40.dp, iconSize = 20.dp, background = Color.Transparent, tint = h.fg)
        }
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 12.dp),
        ) {
            MenuEntry(
                "All spaces", state.all.of(section), state.space == null, h, chosen, bold = true,
                lead = { AllSpacesIcon(state.spaces.map { it.space }, h, quiet = quiet) },
            ) { pick(null) }
            state.spaces.forEach { s ->
                val id = s.space.id
                val open = id !in closed
                MenuEntry(
                    s.space.name, s.count.of(section), state.space == id && project == null, h, chosen, bold = true,
                    lead = {
                        val turn by animateFloatAsState(if (open) 0f else -90f, label = "fold")
                        Box(
                            Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .clickable(role = Role.Button) { onAction(SideMenuAction.Folded(id, folded = open)) }
                                .semantics { contentDescription = (if (open) "Close " else "Open ") + s.space.name },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(AppIcons.ChevronDown, null, tint = h.fg.copy(alpha = 0.75f), modifier = Modifier.size(18.dp).rotate(turn))
                        }
                        // the space shown keeps its mark when one of its projects is chosen
                        SpaceIcon(s.space, on = state.space == id, h, quiet = quiet)
                    },
                    leadWidth = 0.dp,
                ) { pick(id) }
                AnimatedVisibility(open) {
                    Column {
                        MenuEntry(
                            "Inbox", s.inbox.of(section), state.space == id && project == NO_PROJECT, h, chosen, indent = true,
                            lead = { Icon(AppIcons.Inbox, null, tint = h.fg.copy(alpha = 0.85f), modifier = Modifier.size(18.dp)) },
                        ) { pick(id, NO_PROJECT) }
                        s.projects.forEach { p ->
                            MenuEntry(
                                p.project.name, p.count.of(section), state.space == id && project == p.project.id.value, h, chosen, indent = true,
                                lead = { Icon(ProjectIcons.of(p.project), null, tint = h.fg.copy(alpha = 0.85f), modifier = Modifier.size(18.dp)) },
                            ) { pick(id, p.project.id.value) }
                        }
                    }
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(h.fg.copy(alpha = 0.14f)))
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClickLabel = "Open Profile", onClick = onOpenProfile)
                .padding(start = 20.dp, end = 16.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.size(40.dp).background(chosen, CircleShape), contentAlignment = Alignment.Center) {
                if (!ProfilePhotoImage(40.dp)) Text(state.initials, color = h.fg, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            }
            Column(Modifier.weight(1f)) {
                Text(state.name, color = h.fg, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("Profile & settings", color = h.fg.copy(alpha = 0.75f), fontSize = 13.sp)
            }
            Icon(AppIcons.Settings, null, tint = h.fg, modifier = Modifier.size(22.dp))
        }
    }
}

/** One line of the menu: what leads it ([lead]), its name, how many things it holds; [on] when it is the one shown. */
@Composable
private fun MenuEntry(
    name: String,
    count: Int,
    on: Boolean,
    h: Header,
    chosen: Color,
    bold: Boolean = false,
    indent: Boolean = false,
    leadWidth: Dp = 24.dp,
    lead: @Composable RowScope.() -> Unit,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = if (indent) 32.dp else 0.dp, top = 2.dp, bottom = 2.dp)
            .height(46.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (on) chosen else Color.Transparent)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {
                selected = on
                contentDescription = "$name, $count"
            }
            .padding(start = if (leadWidth > 0.dp) 14.dp else 2.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (leadWidth > 0.dp) Box(Modifier.width(leadWidth), contentAlignment = Alignment.Center) { Row { lead() } } else lead()
        Text(
            name, color = h.fg, fontSize = 15.sp, fontWeight = if (bold || on) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
        )
        Text("$count", color = h.fg.copy(alpha = 0.7f), fontSize = 13.sp)
    }
}

/**
 * The top of an overview: ☰ at the left, Search and the screen's own [actions] at the right, [beforeSearch] just
 * left of Search (Focus's tomato). As the page's big title goes up ([titleShown] from 0 to 1), where the page is
 * ([BarPlaceTitle]: the space or All spaces, and what is there) comes here, as the small size has it; without a
 * [place], the page's [title]. Small ([Appearance.compact], with a [place]) the page has no big title: where it is
 * is here all the time, beside ☰, in the room the bar has anyway.
 */
@Composable
fun MenuBar(
    h: Header, title: String, titleShown: Float, onMenu: () -> Unit, onSearch: () -> Unit,
    beforeSearch: @Composable RowScope.() -> Unit = {},
    /** Where the page is, for the bar of the small size. */
    place: BarPlace? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val fill = if (Appearance.lowColour) h.fill else Color.White.copy(alpha = 0.2f)
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = HeaderSizes.barTop),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        RoundIconButton(AppIcons.Menu, "Menu: spaces and projects", onMenu, iconSize = 22.dp, background = fill, tint = h.fg)
        if (Appearance.compact && place != null) {
            BarPlaceTitle(place, h, Modifier.weight(1f).padding(start = 6.dp))
        } else {
            val shown = Modifier.graphicsLayer { alpha = ((titleShown - 0.6f) / 0.4f).coerceIn(0f, 1f) }
                // read once, from the big title, while this one can't be seen
                .then(if (titleShown < 0.6f) Modifier.clearAndSetSemantics {} else Modifier)
            if (place != null) BarPlaceTitle(place, h, Modifier.weight(1f).padding(start = 6.dp).then(shown))
            else Text(
                title, color = h.title, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(start = 4.dp).then(shown),
            )
        }
        beforeSearch()
        RoundIconButton(AppIcons.Search, "Search", onSearch, iconSize = 22.dp, background = fill, tint = h.fg)
        actions()
    }
}

/**
 * The + over a list: Add, in the colour of the space shown, lit from above (a soft gradient to a deeper tone) and
 * with a shadow in its own colour, so it reads as the one thing to press.
 */
@Composable
fun AddButton(color: Color, onColor: Color, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier
            .size(62.dp)
            .shadow(14.dp, shape, ambientColor = color, spotColor = color)
            .clip(shape)
            .background(Brush.linearGradient(listOf(lerp(color, Color.White, 0.14f), color, lerp(color, Color.Black, 0.12f))))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "Add" },
        contentAlignment = Alignment.Center,
    ) {
        Icon(AppIcons.Plus, null, tint = onColor, modifier = Modifier.size(28.dp))
    }
}

/**
 * A list starts from the top when another space or project is picked in the menu, as on the web: [toTop]
 * runs when [shown] changes, not when the list comes back (from a task, a note).
 */
@Composable
fun TopOnNewChoice(shown: Any?, toTop: suspend () -> Unit) {
    var last by remember { mutableStateOf(shown) }
    LaunchedEffect(shown) {
        if (shown != last) {
            last = shown
            toTop()
        }
    }
}

/** What an overview (Tasks, Notes, Focus, Timeline) does: opens the menu, Search, Add (a + on Tasks and Notes only). */
class MenuActions(val onMenu: () -> Unit, val onSearch: () -> Unit, val onAdd: () -> Unit)

/** The height of the navigation bar (Material 3's short bar), above the phone's own bar: the + goes above it. */
val NavBarHeight = 64.dp
