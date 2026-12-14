package com.gabriele.pallino.ui.notes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gabriele.pallino.logic.NoteKind
import com.gabriele.pallino.logic.notesTab
import com.gabriele.pallino.ui.AppIcons
import com.gabriele.pallino.ui.theme.Header
import com.gabriele.pallino.ui.theme.HeaderSizes

/**
 * The two tabs of Notes on its header [h]: the notes (text and lists) and the bookmarks, one always shown ([notesTab]
 * of [kind]), underlined in the header's strong colour.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteKindTabs(kind: NoteKind, h: Header, modifier: Modifier = Modifier, onPick: (NoteKind) -> Unit) {
    val tabs = listOf(Triple("Notes", NoteKind.Text, AppIcons.NoteDoc), Triple("Bookmarks", NoteKind.Bookmarks, AppIcons.Bookmark))
    val shown = tabs.indexOfFirst { it.second == notesTab(kind) }
    PrimaryTabRow(
        selectedTabIndex = shown,
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp),
        containerColor = Color.Transparent,
        contentColor = h.fg,
        indicator = {
            TabRowDefaults.PrimaryIndicator(
                Modifier.tabIndicatorOffset(shown, matchContentSize = true), width = androidx.compose.ui.unit.Dp.Unspecified,
                height = 3.dp, color = h.accent,
            )
        },
        // no line under the tabs: the page below, with its rounded corners, already parts them from the notes
        divider = {},
    ) {
        tabs.forEachIndexed { i, (name, k, icon) ->
            val on = i == shown
            Tab(
                selected = on,
                onClick = { if (!on) onPick(k) },
                selectedContentColor = h.title,
                unselectedContentColor = h.fg.copy(alpha = 0.7f),
            ) {
                Row(
                    Modifier.padding(vertical = HeaderSizes.tabPadding),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(icon, null, modifier = Modifier.size(HeaderSizes.tabIcon))
                    Text(name, fontSize = HeaderSizes.tabText, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium)
                }
            }
        }
    }
}
