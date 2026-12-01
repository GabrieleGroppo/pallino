package com.gabriele.pallino.ui.capture

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animate
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.PopupProperties
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.settings.QuickToggle
import com.gabriele.pallino.ui.AppIcons
import com.gabriele.pallino.ui.theme.Ink
import com.gabriele.pallino.ui.theme.main
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** A quick toggle on Add: a tile above the navigation bar, or a pill above the keyboard. */
internal class Tile(
    val label: String,
    val icon: ImageVector,
    val set: Boolean,
    val sub: String = "",
    /** When set, a tap opens this menu instead of running [onClick]. */
    val menu: List<MenuEntry>? = null,
    /**
     * A menu for the bar over the keyboard only (a few choices, picked without the keyboard going down); on the
     * tiles, with the keyboard down, a tap runs [onClick], which opens its sheet.
     */
    val keyboardMenu: List<MenuEntry>? = null,
    val onClick: () -> Unit,
)

/** Rows of a tile's context menu. */
internal sealed class MenuEntry {
    class Header(val label: String) : MenuEntry()
    class Item(val label: String, val icon: ImageVector? = null, val tint: Color? = null, val selected: Boolean = false, val action: () -> Unit) : MenuEntry()
    data object Divider : MenuEntry()
}

/**
 * Runs the tile's action on tap, or opens its context menu when it has one. [keepKeyboard]: the tile is on the bar
 * over the keyboard, where its [Tile.keyboardMenu] is its menu too.
 */
@Composable
internal fun WithMenu(t: Tile, modifier: Modifier, keepKeyboard: Boolean = false, content: @Composable (tap: () -> Unit) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val menu = t.menu ?: t.keyboardMenu?.takeIf { keepKeyboard }
    Box(modifier) {
        content { if (menu != null) open = true else t.onClick() }
        if (menu != null) {
            DropdownMenu(
                expanded = open,
                onDismissRequest = { open = false },
                // a focusable popup takes the focus from the text field, the keyboard goes down and the bar it
                // was opened from disappears under it
                properties = PopupProperties(focusable = !keepKeyboard),
                shape = RoundedCornerShape(16.dp),
                containerColor = Ink.Elevated,
            ) {
                menu.forEach { e ->
                    when (e) {
                        is MenuEntry.Header -> Text(
                            e.label, color = Ink.Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 2.dp),
                        )
                        MenuEntry.Divider -> HorizontalDivider(Modifier.padding(vertical = 4.dp), color = Ink.Line)
                        is MenuEntry.Item -> DropdownMenuItem(
                            text = { Text(e.label, color = Ink.Text, fontSize = 15.sp, fontWeight = if (e.selected) FontWeight.Bold else null) },
                            onClick = {
                                open = false
                                e.action()
                            },
                            leadingIcon = if (e.icon != null) ({ Icon(e.icon, null, tint = e.tint ?: Ink.Muted, modifier = Modifier.size(20.dp)) }) else null,
                            trailingIcon = if (e.selected) ({ Icon(AppIcons.Check, null, tint = Ink.Text, modifier = Modifier.size(18.dp)) }) else null,
                        )
                    }
                }
            }
        }
    }
}

/** Two tiles in the first row (one alone takes the row)… */
private const val PER_ROW = 2

/** …and three smaller ones in each row under it. */
private const val PER_SMALL_ROW = 3

/** How fast a fling has to be (px/s) to open or close the panel whatever the distance pulled. */
private const val FLING = 600f

/**
 * The quick toggles above the navigation bar. Only the first row shows, two tiles; the others are under it, three to
 * a row and smaller, and come up as the panel is pulled up (or its handle tapped). Pulled down, they go back.
 * [expanded] is where it was left.
 */
@Composable
internal fun TilePanel(tiles: List<Tile>, cur: Space, expanded: Boolean, onExpanded: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val first = tiles.take(PER_ROW)
    val more = tiles.drop(PER_ROW)
    val scope = rememberCoroutineScope()
    // how much of the other rows shows: 0 folded, 1 all of them; it follows the finger, then settles
    var shown by remember { mutableFloatStateOf(if (expanded) 1f else 0f) }
    var moreHeight by remember { mutableIntStateOf(0) }
    // folded away, the other rows aren't there for TalkBack either
    val folded by remember { derivedStateOf { shown == 0f } }
    var settling by remember { mutableStateOf<Job?>(null) }
    fun settle(open: Boolean) {
        settling?.cancel()
        onExpanded(open)
        settling = scope.launch { animate(shown, if (open) 1f else 0f) { v, _ -> shown = v } }
    }
    val drag = rememberDraggableState { delta ->
        if (moreHeight > 0) shown = (shown - delta / moreHeight).coerceIn(0f, 1f)
    }
    Column(
        modifier.then(
            if (more.isEmpty()) Modifier else Modifier.draggable(
                drag, Orientation.Vertical,
                onDragStarted = { settling?.cancel() },
                onDragStopped = { velocity ->
                    settle(
                        when {
                            velocity < -FLING -> true
                            velocity > FLING -> false
                            else -> shown > 0.5f
                        },
                    )
                },
            ),
        ),
    ) {
        // the handle says the panel can be pulled; a tap on it opens or closes it
        Box(
            Modifier
                .fillMaxWidth()
                .height(16.dp)
                .then(
                    if (more.isEmpty()) Modifier else Modifier
                        .clickable(role = Role.Button, onClickLabel = if (expanded) "Show fewer" else "Show more") { settle(!expanded) }
                        .semantics {
                            contentDescription = "More quick toggles"
                            stateDescription = if (expanded) "Shown" else "Hidden"
                        },
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (more.isNotEmpty()) Box(Modifier.size(width = 32.dp, height = 4.dp).background(Ink.Handle, RoundedCornerShape(2.dp)))
        }
        Column(Modifier.padding(horizontal = 16.dp)) {
            TileRow(first, cur)
            if (more.isNotEmpty()) {
                Box(
                    Modifier
                        .then(if (folded) Modifier.clearAndSetSemantics {} else Modifier)
                        .clipToBounds()
                        .layout { measurable, constraints ->
                            // measured whole, shown as far as the panel is pulled
                            val p = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
                            layout(p.width, (p.height * shown).roundToInt()) { p.place(0, 0) }
                        },
                ) {
                    Column(
                        Modifier.onSizeChanged { moreHeight = it.height }.padding(top = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        more.chunked(PER_SMALL_ROW).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                row.forEach { SmallTile(it, cur, Modifier.weight(1f)) }
                                // a row not full keeps the columns of the others
                                repeat(PER_SMALL_ROW - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TileRow(row: List<Tile>, cur: Space) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        row.forEach { BigTile(it, cur, Modifier.weight(1f)) }
    }
}

private fun tileColors(set: Boolean, cur: Space): Pair<Color, Color> = if (set) cur.main to Color.White else Ink.Chip to Ink.Text

@Composable
private fun BigTile(t: Tile, cur: Space, modifier: Modifier) = WithMenu(t, modifier) { tap ->
    val (bg, fg) = tileColors(t.set, cur)
    val shape = RoundedCornerShape(20.dp)
    val tileBg by animateColorAsState(bg, label = "tile")
    Row(
        Modifier
            .fillMaxWidth()
            .height(64.dp)
            .clip(shape)
            .background(tileBg)
            .clickable(role = Role.Button, onClick = tap)
            .semantics { contentDescription = "${t.label}: ${t.sub}" }
            .padding(start = 10.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier
                .size(40.dp)
                .background(if (t.set) Color.White.copy(alpha = 0.22f) else Ink.Surface, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(t.icon, null, tint = fg, modifier = Modifier.size(20.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(t.label, color = fg, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(t.sub, color = if (t.set) fg else Ink.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** A tile of the rows under the first: the icon without its circle, the name and what is written, smaller. */
@Composable
private fun SmallTile(t: Tile, cur: Space, modifier: Modifier) = WithMenu(t, modifier) { tap ->
    val (bg, fg) = tileColors(t.set, cur)
    val shape = RoundedCornerShape(16.dp)
    val tileBg by animateColorAsState(bg, label = "tile")
    Row(
        Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(shape)
            .background(tileBg)
            .clickable(role = Role.Button, onClick = tap)
            .semantics { contentDescription = "${t.label}: ${t.sub}" }
            .padding(start = 10.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(t.icon, null, tint = fg, modifier = Modifier.size(18.dp))
        Column(Modifier.weight(1f)) {
            Text(t.label, color = fg, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(t.sub, color = if (t.set) fg else Ink.Muted, fontSize = 11.sp, lineHeight = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** What a quick toggle is called, in its tile and in Profile. */
internal fun quickToggleLabel(t: QuickToggle): String = when (t) {
    QuickToggle.Todo -> "To-do"
    QuickToggle.Photo -> "Photo text"
    else -> t.name
}

internal fun quickToggleIcon(t: QuickToggle): ImageVector = when (t) {
    QuickToggle.Style -> AppIcons.Bullets
    QuickToggle.Project -> AppIcons.Folder
    QuickToggle.Date -> AppIcons.Cal
    QuickToggle.Priority -> AppIcons.Flag
    QuickToggle.Reminder -> AppIcons.Bell
    QuickToggle.Deadline -> AppIcons.Deadline
    QuickToggle.Duration -> AppIcons.Hourglass
    QuickToggle.Tags -> AppIcons.Tag
    QuickToggle.Person -> AppIcons.Person
    QuickToggle.Place -> AppIcons.Place
    QuickToggle.Repeat -> AppIcons.Repeat
    QuickToggle.Todo -> AppIcons.Todo
    QuickToggle.Template -> AppIcons.Template
    QuickToggle.Photo -> AppIcons.PhotoText
}

/** The modes of Add that have [t]: a task all of the shortcuts, a note its few, a list Style and its title's. */
internal fun quickToggleModes(t: QuickToggle): Set<AddMode> = when (t) {
    QuickToggle.Style -> setOf(AddMode.List)
    QuickToggle.Project, QuickToggle.Date, QuickToggle.Tags -> AddMode.entries.toSet()
    QuickToggle.Todo, QuickToggle.Template, QuickToggle.Photo -> setOf(AddMode.Note)
    else -> setOf(AddMode.Task)
}
