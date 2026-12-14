package com.gabriele.pallino.ui.notes

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gabriele.pallino.logic.NoteKind
import com.gabriele.pallino.logic.notesTab
import com.gabriele.pallino.ui.AppIcons
import com.gabriele.pallino.ui.theme.HeaderSizes

/** Notes and Bookmarks share the selection colours of the bottom navigation bar. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteKindTabs(
    kind: NoteKind, activeBg: Color, activeFg: Color, inactiveFg: Color,
    modifier: Modifier = Modifier, onPick: (NoteKind) -> Unit,
) {
    val tabs = listOf(Triple("Notes", NoteKind.Text, AppIcons.NoteDoc), Triple("Bookmarks", NoteKind.Bookmarks, AppIcons.Bookmark))
    val shown = notesTab(kind)
    val colors = SegmentedButtonDefaults.colors(
        activeContainerColor = activeBg, activeContentColor = activeFg, activeBorderColor = activeBg,
        inactiveContainerColor = Color.Transparent, inactiveContentColor = inactiveFg, inactiveBorderColor = inactiveFg.copy(alpha = 0.3f),
    )
    SingleChoiceSegmentedButtonRow(modifier) {
        tabs.forEachIndexed { i, (name, k, icon) ->
            val on = k == shown
            SegmentedButton(
                selected = on,
                onClick = { if (!on) onPick(k) },
                shape = SegmentedButtonDefaults.itemShape(i, tabs.size),
                colors = colors,
                // its own icon rather than the tick, on both: which one is chosen is in the colour
                icon = { Icon(icon, null, modifier = Modifier.size(HeaderSizes.tabIcon)) },
                contentPadding = PaddingValues(horizontal = 14.dp),
                modifier = Modifier.height(HeaderSizes.smallChip),
            ) {
                Text(name, fontSize = HeaderSizes.tabText, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium)
            }
        }
    }
}
