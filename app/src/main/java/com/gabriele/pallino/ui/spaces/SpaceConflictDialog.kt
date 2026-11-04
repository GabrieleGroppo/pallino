package com.gabriele.pallino.ui.spaces

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.gabriele.pallino.data.spaces.SpaceNameConflict
import com.gabriele.pallino.logic.spaces.ProjectMove

/**
 * Two spaces made apart have one name. Nothing has mixed, and both stay as they are until the user answers: a tap
 * outside doesn't close it. [moves] says what a merge would do to the projects.
 */
@Composable
fun SpaceConflictDialog(conflict: SpaceNameConflict, moves: List<ProjectMove>, onAction: (SpaceConflictAction) -> Unit) {
    AlertDialog(
        onDismissRequest = {},
        title = { Text("Two spaces called “${conflict.keptName}”") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "They were made apart, so they are different spaces, and the second is now called “${conflict.renamedName}”. " +
                        "Keep both, or merge them: what is in “${conflict.renamedName}” moves to “${conflict.keptName}”.",
                )
                if (moves.isNotEmpty()) {
                    Text("If you merge:")
                    ProjectMoveLines(moves, conflict.renamedName, conflict.keptName)
                }
            }
        },
        confirmButton = { TextButton(onClick = { onAction(SpaceConflictAction.Merge(conflict)) }) { Text("Merge") } },
        dismissButton = { TextButton(onClick = { onAction(SpaceConflictAction.KeepBoth(conflict)) }) { Text("Keep both") } },
    )
}
