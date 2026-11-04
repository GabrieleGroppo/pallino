package com.gabriele.pallino.ui.spaces

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import com.gabriele.pallino.data.spaces.SpaceNameConflict

/**
 * Two spaces made apart have one name. Nothing has mixed, and both stay as they are until the user answers: a tap
 * outside doesn't close it.
 */
@Composable
fun SpaceConflictDialog(conflict: SpaceNameConflict, onAction: (SpaceConflictAction) -> Unit) {
    AlertDialog(
        onDismissRequest = {},
        title = { Text("Two spaces called “${conflict.keptName}”") },
        text = {
            Text(
                "They were made apart, so they are different spaces, and the second is now called “${conflict.renamedName}”. " +
                    "Keep both, or merge them: what is in “${conflict.renamedName}” moves to “${conflict.keptName}”.",
            )
        },
        confirmButton = { TextButton(onClick = { onAction(SpaceConflictAction.Merge(conflict)) }) { Text("Merge") } },
        dismissButton = { TextButton(onClick = { onAction(SpaceConflictAction.KeepBoth(conflict)) }) { Text("Keep both") } },
    )
}
