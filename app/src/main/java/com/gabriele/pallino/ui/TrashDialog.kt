package com.gabriele.pallino.ui

import com.gabriele.pallino.ui.theme.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabriele.pallino.data.AppStore
import com.gabriele.pallino.data.TRASH_DAYS
import com.gabriele.pallino.data.Trashed
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/** "Today, 9:12 · 30 days left": when it was deleted, and how long it stays. */
fun trashedWhen(e: Trashed, now: LocalDateTime = LocalDateTime.now()): String {
    val days = ChronoUnit.DAYS.between(e.at.toLocalDate(), now.toLocalDate())
    val whenLabel = when (days) {
        0L -> "Today, %d:%02d".format(e.at.hour, e.at.minute)
        1L -> "Yesterday"
        else -> "$days days ago"
    }
    val left = (TRASH_DAYS - days).coerceAtLeast(1)
    return "$whenLabel · $left " + (if (left == 1L) "day" else "days") + " left"
}

/** Profile → Trash: what has been deleted in the last 30 days, each with Restore; and Empty trash, asked twice. */
@Composable
fun TrashDialog(store: AppStore, toaster: Toaster, onClose: () -> Unit) {
    var confirmEmpty by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Trash") },
        text = {
            if (store.trash.isEmpty()) {
                Text("Nothing here. What you delete stays $TRASH_DAYS days, to put it back.")
            } else {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    store.trash.forEach { e ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(e.label, color = Ink.Text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                Text(trashedWhen(e), color = Ink.Muted, fontSize = 13.sp)
                            }
                            TextButton(onClick = { if (store.restore(e.id)) toaster.show("Put back") }) { Text("Restore") }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Close") } },
        dismissButton = {
            if (store.trash.isNotEmpty()) TextButton(onClick = { confirmEmpty = true }) { Text("Empty trash", color = Ink.Danger) }
        },
    )
    if (confirmEmpty) {
        AlertDialog(
            onDismissRequest = { confirmEmpty = false },
            title = { Text("Empty the trash?") },
            text = { Text("${store.trash.size} deleted " + (if (store.trash.size == 1) "thing goes" else "things go") + " for good.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmEmpty = false
                    store.emptyTrash()
                }) { Text("Empty", color = Ink.Danger) }
            },
            dismissButton = { TextButton(onClick = { confirmEmpty = false }) { Text("Cancel") } },
        )
    }
}
