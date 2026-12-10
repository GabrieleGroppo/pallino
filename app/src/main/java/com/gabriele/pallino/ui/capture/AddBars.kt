package com.gabriele.pallino.ui.capture

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.gabriele.pallino.logic.ListStyle
import com.gabriele.pallino.ui.AppIcons
import com.gabriele.pallino.ui.notes.BarButton
import com.gabriele.pallino.ui.notes.EditorBar
import com.gabriele.pallino.ui.notes.Group
import com.gabriele.pallino.ui.notes.ListDraft
import com.gabriele.pallino.ui.notes.listStyleIcon
import com.gabriele.pallino.ui.notes.listStyleLabel
import com.gabriele.pallino.ui.theme.Header

/*
 * Add's bars, at the bottom and over the keyboard: the editor of notes' bar, with what fits what is written. A note has
 * the formatting (FormatBar), a task its shortcuts, a list its ticks and indent; Project, the tags and the date are on
 * each of them.
 */

/**
 * A quick toggle as a button of a bar over the keyboard: its icon, lit when what it writes is written ([Tile.set]),
 * marked while its choices are open above the bar ([Tile.open]); a menu (Project) opens over the keyboard, which stays
 * up.
 */
@Composable
internal fun BarTile(t: Tile, h: Header) = WithMenu(t, Modifier, keepKeyboard = true) { tap ->
    BarButton(t.icon, if (t.sub.isEmpty()) t.label else "${t.label}: ${t.sub}", h, on = t.set, open = t.open, chevron = t.menu != null, onClick = tap)
}

/**
 * Writing a task: the bar a note has over the keyboard, with the task's shortcuts instead of the formatting ([tiles],
 * in the order set in Profile, each opening its choices above the bar), then Undo and Redo. Prettify comes first
 * where AI can tidy the task ([onPrettify]), lit while it does ([prettifyOn]) and once the task is what it made of it
 * ([prettified]): then it says As written, the way back.
 */
@Composable
internal fun TaskBar(
    tiles: List<Tile>,
    h: Header,
    canUndo: Boolean,
    canRedo: Boolean,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    modifier: Modifier = Modifier,
    onPrettify: (() -> Unit)? = null,
    prettifyOn: Boolean = false,
    prettified: Boolean = false,
    canPrettify: Boolean = true,
) = EditorBar(h, "Task shortcuts", modifier) {
    if (onPrettify != null) Group {
        BarButton(AppIcons.Sparkle, if (prettified) "As written" else "Prettify", h, on = prettifyOn || prettified, enabled = canPrettify, onClick = onPrettify)
    }
    if (tiles.isNotEmpty()) Group { tiles.forEach { BarTile(it, h) } }
    Group {
        BarButton(AppIcons.Undo, "Undo", h, enabled = canUndo, onClick = onUndo)
        BarButton(AppIcons.Redo, "Redo", h, enabled = canRedo, onClick = onRedo)
    }
}

/**
 * A list's bar: its style (ticks, dots or numbers, picked from the choices above the bar: [styleOpen] while they are)
 * and the indent of the item with the cursor, as on its page, then [tiles] (its Project, tags and the date of its
 * title), which open their choices above the bar too.
 */
@Composable
internal fun ListBar(
    list: ListDraft, tiles: List<Tile>, h: Header, styleOpen: Boolean, onStyle: () -> Unit, modifier: Modifier = Modifier,
    /** An item moved in or out: a list's page saves it. */
    onChanged: () -> Unit = {},
) = EditorBar(h, "List", modifier) {
    Group {
        BarButton(listStyleIcon(list.style), "Style: ${listStyleLabel(list.style)}", h, open = styleOpen, onClick = onStyle)
        BarButton(AppIcons.Indent, "Indent", h, enabled = list.canIndent(list.focused)) {
            list.focused?.let(list::indent)
            onChanged()
        }
        BarButton(AppIcons.Outdent, "Outdent", h, enabled = list.canOutdent(list.focused)) {
            list.focused?.let(list::outdent)
            onChanged()
        }
    }
    if (tiles.isNotEmpty()) Group { tiles.forEach { BarTile(it, h) } }
}
