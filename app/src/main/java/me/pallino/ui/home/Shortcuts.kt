package me.pallino.ui.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.pallino.data.settings.HomeShortcut
import me.pallino.ui.AppIcons
import me.pallino.ui.RoundIconButton
import me.pallino.ui.common.DragHandle
import me.pallino.ui.common.ReorderableColumn
import me.pallino.ui.theme.CodeFamily
import me.pallino.ui.theme.Ink
import me.pallino.ui.theme.WorkspaceInk
import me.pallino.ui.theme.main
import me.pallino.ui.workspace.FolderGlyph
import me.pallino.ui.workspace.NoteGlyph
import me.pallino.ui.workspace.PathField
import me.pallino.ui.workspace.PathTarget
import me.pallino.ui.workspace.PlaceTile
import me.pallino.ui.workspace.SheetHead
import me.pallino.ui.workspace.folderIcon

private const val IN_ROW = 4

/** How many notes the sheet offers before anything is typed: the ones written last. */
private const val NOTES_OFFERED = 6

/** The shortcuts as icons on a desktop, four to a row, each over its name. Held, one opens the sheet they are chosen in. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ShortcutIcons(shortcuts: List<ShortcutUi>, onOpen: (ShortcutUi) -> Unit, onEdit: () -> Unit) {
    Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp)) {
        shortcuts.chunked(IN_ROW).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { s ->
                    Column(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .combinedClickable(role = Role.Button, onLongClickLabel = "Edit shortcuts", onLongClick = onEdit) { onOpen(s) }
                            .semantics(mergeDescendants = true) { contentDescription = "${s.name}, ${s.where}" }
                            .padding(horizontal = 4.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ShortcutGlyph(s, 38.dp, WorkspaceInk.Page)
                        Text(
                            s.name, color = Ink.Text, fontSize = 12.5.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                // the last row's as wide as the others
                repeat(IN_ROW - row.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}

/** A note's sheet, or a folder with a small tile of the section it opens in: a project's tasks aren't its notes. */
@Composable
private fun ShortcutGlyph(s: ShortcutUi, size: Dp, page: androidx.compose.ui.graphics.Color) {
    val folder = s.folder
    if (folder == null) NoteGlyph(s.space.main, size = size)
    else Box {
        FolderGlyph(s.space.main, folderIcon(s.space, folder.project, s.icon), size = size)
        val tile = size * 0.44f
        Box(
            Modifier.align(Alignment.BottomEnd).offset(tile * 0.35f, tile * 0.3f).background(page, RoundedCornerShape(tile * 0.4f)).padding(1.5.dp),
        ) { PlaceTile(PathTarget.Overview(folder.section), tile) }
    }
}

/**
 * What Home has shortcuts to: the ones [kept], to put in order or take off, then the notes written last and the folders to
 * add; what is typed finds any of them.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ShortcutsSheet(
    kept: List<ShortcutUi>, choices: List<ShortcutUi>, onKeep: (HomeShortcut, Boolean) -> Unit, onMove: (from: Int, to: Int) -> Unit, onDismiss: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    // other words, another list: from its top, not from what was there and still is
    val list = rememberLazyListState()
    LaunchedEffect(query) { list.scrollToItem(0) }
    val byShortcut = kept.associateBy { it.shortcut }
    val found = remember(choices, query) { if (query.isBlank()) emptyList() else choices.matching(query) }
    val (notes, folders) = remember(choices, kept) {
        val (n, f) = choices.filter { it.shortcut !in byShortcut }.partition { it.folder == null }
        n.take(NOTES_OFFERED) to f
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Ink.Elevated) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(start = 20.dp, end = 20.dp, bottom = 16.dp)) {
            Text(
                "Shortcuts", color = Ink.Text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(bottom = 12.dp).semantics { heading() },
            )
            PathField(query, { query = it }, hint = "Find a note or folder…", label = "Note or folder") {
                found.firstOrNull()?.let { onKeep(it.shortcut, true); query = "" }
            }
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 480.dp), list, contentPadding = PaddingValues(top = 4.dp, bottom = 8.dp)) {
                fun some(title: String, some: List<ShortcutUi>) {
                    if (some.isEmpty()) return
                    item(key = title) { SheetHead(title) }
                    items(some, key = { it.shortcut.toString() }) { c ->
                        ChoiceRow(c, c.shortcut in byShortcut) { onKeep(c.shortcut, it) }
                    }
                }
                if (query.isNotBlank()) {
                    if (found.isEmpty()) item { Text("Nothing by that name.", color = Ink.Muted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 16.dp)) }
                    val (n, f) = found.partition { it.folder == null }
                    // what the keyboard's Go adds is at the top
                    if (found.firstOrNull()?.folder == null) { some("Notes", n); some("Folders", f) } else { some("Folders", f); some("Notes", n) }
                } else {
                    // there when empty too: at the top of the list, it stays in sight as the first one is added
                    item(key = "kept") {
                        SheetHead("On Home")
                        if (kept.isEmpty()) Text("Nothing yet. Tap what you open often.", color = Ink.Muted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 8.dp))
                        else ReorderableColumn(kept.map { it.shortcut }, onMove) { id, modifier, handle ->
                            byShortcut[id]?.let { KeptRow(it, modifier, handle) { onKeep(id, false) } }
                        }
                    }
                    some("Notes", notes)
                    some("Folders", folders)
                }
            }
        }
    }
}

/** One on Home: its place is changed by its handle, and the cross takes it off. */
@Composable
private fun KeptRow(s: ShortcutUi, modifier: Modifier, handle: Modifier, onRemove: () -> Unit) {
    Row(
        modifier.fillMaxWidth().background(Ink.Elevated, RoundedCornerShape(12.dp)).padding(start = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        ShortcutGlyph(s, 24.dp, Ink.Elevated)
        Column(Modifier.weight(1f)) {
            Text(s.name, color = Ink.Text, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Where(s)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundIconButton(
                AppIcons.Close, "Remove ${s.name}", onRemove, size = 44.dp, iconSize = 18.dp,
                background = androidx.compose.ui.graphics.Color.Transparent, tint = Ink.Muted,
            )
            DragHandle(s.name, handle)
        }
    }
}

/** One to add; already on Home it is ticked, and a tap takes it off. */
@Composable
private fun ChoiceRow(s: ShortcutUi, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .toggleable(on, role = Role.Checkbox, onValueChange = onChange)
            .semantics(mergeDescendants = true) { contentDescription = "${s.name}, ${s.where}" }
            .heightIn(min = 52.dp)
            .padding(start = 2.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        ShortcutGlyph(s, 24.dp, Ink.Elevated)
        Column(Modifier.weight(1f)) {
            Text(s.name, color = Ink.Text, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Where(s)
        }
        Icon(if (on) AppIcons.Check else AppIcons.Plus, null, tint = if (on) Ink.Text else Ink.Muted, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun Where(s: ShortcutUi) = Text(
    s.where + "/", color = Ink.Muted, fontSize = 11.5.sp, fontFamily = CodeFamily, maxLines = 1, overflow = TextOverflow.Ellipsis,
)
