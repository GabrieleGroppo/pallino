package com.gabriele.pallino.ui.capture

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.PopupProperties
import com.gabriele.pallino.data.settings.QuickToggle
import com.gabriele.pallino.ui.AppIcons
import com.gabriele.pallino.ui.theme.Ink

/** A quick toggle on Add: a button of the bar of what is written. */
internal class Tile(
    val label: String,
    val icon: ImageVector,
    val set: Boolean,
    val sub: String = "",
    /** When set, a tap opens this menu instead of running [onClick]. */
    val menu: List<MenuEntry>? = null,
    /** Its choices are open above a task's bar. */
    val open: Boolean = false,
    val onClick: () -> Unit,
)

/** Rows of a tile's context menu. */
internal sealed class MenuEntry {
    class Header(val label: String) : MenuEntry()
    class Item(val label: String, val icon: ImageVector? = null, val tint: Color? = null, val selected: Boolean = false, val action: () -> Unit) : MenuEntry()
    data object Divider : MenuEntry()
}

/** Runs the tile's action on tap, or opens its context menu when it has one. */
@Composable
internal fun WithMenu(t: Tile, modifier: Modifier, keepKeyboard: Boolean = false, content: @Composable (tap: () -> Unit) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val menu = t.menu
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
