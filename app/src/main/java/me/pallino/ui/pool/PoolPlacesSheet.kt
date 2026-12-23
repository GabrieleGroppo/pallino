package me.pallino.ui.pool

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.pallino.ui.theme.Ink
import me.pallino.ui.workspace.PathTarget
import me.pallino.ui.workspace.PlaceTile
import me.pallino.ui.workspace.WorkspaceSection

/** The few other pages there are, by name: what the pool doesn't show by itself. [notes] are those of the place one is in. */
private fun places(notes: PathTarget) = listOf(
    Triple("Notes", "Everything you wrote", notes),
    Triple("Timeline", "Your days, with the calendar", PathTarget.Overview(WorkspaceSection.Timeline)),
    Triple("Focus", "What matters today", PathTarget.Overview(WorkspaceSection.Focus)),
    Triple("Spaces and people", "Who you share with", PathTarget.Spaces),
    Triple("Profile and settings", "Backup, account, looks", PathTarget.Profile),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PoolPlacesSheet(notes: PathTarget, onGo: (PathTarget) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Ink.Elevated) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(start = 12.dp, end = 12.dp, bottom = 16.dp)) {
            places(notes).forEach { (name, what, target) ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button) { onGo(target) }.heightIn(min = 64.dp).padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    PlaceTile(target, 38.dp)
                    Column(Modifier.weight(1f)) {
                        Text(name, color = Ink.Text, fontSize = 17.sp, fontWeight = FontWeight.Medium)
                        Text(what, color = Ink.Muted, fontSize = 14.sp)
                    }
                }
            }
        }
    }
}
