package com.gabriele.pallino.ui.notes

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.gabriele.pallino.logic.NoteKind
import com.gabriele.pallino.logic.notesTab
import com.gabriele.pallino.ui.AppIcons
import com.gabriele.pallino.ui.ScopeChip
import com.gabriele.pallino.ui.theme.Header
import com.gabriele.pallino.ui.theme.HeaderSizes

/** A chip for each tab, with the same icons as Add. Each keeps its own filters. */
@Composable
fun NoteKindTabs(kind: NoteKind, h: Header, modifier: Modifier = Modifier, onPick: (NoteKind) -> Unit) {
    val tabs = listOf(Triple("Notes", NoteKind.Text, AppIcons.NoteDoc), Triple("Bookmarks", NoteKind.Bookmarks, AppIcons.Bookmark))
    val shown = notesTab(kind)
    Row(
        modifier.horizontalScroll(rememberScrollState()).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        tabs.forEach { (name, k, icon) ->
            val on = k == shown
            ScopeChip(name, on, null, h.strong, h.onStrong, h, height = HeaderSizes.chip, icon = icon, asTab = true) {
                if (!on) onPick(k)
            }
        }
    }
}
