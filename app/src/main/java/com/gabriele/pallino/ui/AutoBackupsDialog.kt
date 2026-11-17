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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabriele.pallino.data.AutoBackup
import com.gabriele.pallino.data.Backup
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import com.gabriele.pallino.data.orNullLogged

/** "Today", "Yesterday", "Sun 25 Oct": the day of an automatic backup. */
fun backupDayLabel(day: LocalDate, today: LocalDate = LocalDate.now()): String = when (day) {
    today -> "Today"
    today.minusDays(1) -> "Yesterday"
    else -> day.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH))
}

/**
 * Profile → Automatic backups: the ones on the phone, newest first, each with what it holds; [onRestore] gets the one
 * picked (the usual "Restore this backup?" follows). Delete all, asked twice.
 */
@Composable
fun AutoBackupsDialog(onRestore: (Backup.Contents) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    var version by remember { mutableIntStateOf(0) }
    var confirmDelete by remember { mutableStateOf(false) }
    // read once per change: a few small files
    val backups = remember(version) {
        AutoBackup.list(context).mapNotNull { f -> runCatching { AutoBackup.dateOf(f)!! to Backup.read(f.readText()) }.orNullLogged("reading ${f.name}") }
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Automatic backups") },
        text = {
            if (backups.isEmpty()) {
                Text("None yet. With Automatic backup on, one is made each day you open Pallino; the last ${AutoBackup.KEEP} stay.")
            } else {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Restoring one replaces what's on the phone now.", color = Ink.Muted, fontSize = 13.sp)
                    backups.forEach { (day, b) ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(backupDayLabel(day), color = Ink.Text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                Text("${b.tasks.size} tasks · ${b.notes.size} notes", color = Ink.Muted, fontSize = 13.sp)
                            }
                            TextButton(onClick = { onRestore(b) }) { Text("Restore") }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Close") } },
        dismissButton = {
            if (backups.isNotEmpty()) TextButton(onClick = { confirmDelete = true }) { Text("Delete all", color = Ink.Danger) }
        },
    )
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete the automatic backups?") },
            text = { Text("The ${backups.size} on this phone go. With Automatic backup on, a new one is made the next time Pallino opens.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    AutoBackup.deleteAll(context)
                    version++
                }) { Text("Delete", color = Ink.Danger) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}
