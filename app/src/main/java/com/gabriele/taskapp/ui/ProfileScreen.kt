package com.gabriele.taskapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabriele.taskapp.data.AppStore
import com.gabriele.taskapp.data.Backup
import com.gabriele.taskapp.data.Ink
import com.gabriele.taskapp.data.Palettes
import com.gabriele.taskapp.data.Spaces
import com.gabriele.taskapp.logic.notesZip
import java.time.LocalDate

/** A simple profile: name, a few numbers, the spaces, and the prototype's settings. */
@Composable
fun ProfileScreen(store: AppStore, toaster: Toaster, onBack: () -> Unit, onOpenSpace: (Int) -> Unit = {}) {
    val focus = LocalFocusManager.current
    var first by remember { mutableStateOf(store.firstName) }
    var last by remember { mutableStateOf(store.lastName) }
    var confirmReset by remember { mutableStateOf(false) }
    var confirmErase by remember { mutableStateOf(false) }
    var pendingBackup by remember { mutableStateOf<Backup.Contents?>(null) }
    val exporter = rememberExporter(toaster)
    val open = store.tasks.count { !it.done }
    val done = store.tasks.count { it.done }

    Column(
        Modifier
            .fillMaxSize()
            .background(Ink.Neutral),
    ) {
        Column(
            Modifier
                .statusBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            RoundIconButton(AppIcons.Back, "Back", onBack, background = Color.White.copy(alpha = 0.12f))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(Modifier.size(72.dp).background(Color.White, CircleShape), contentAlignment = Alignment.Center) {
                    Text(store.initials, color = Ink.Neutral, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                }
                Column(Modifier.weight(1f)) {
                    NameField(first, "First name", 28.sp, ImeAction.Next, { focus.moveFocus(androidx.compose.ui.focus.FocusDirection.Down) }) {
                        first = it
                        if (it.isNotBlank()) store.firstName = it.trim()
                    }
                    NameField(last, "Last name", 22.sp, ImeAction.Done, { focus.clearFocus() }) {
                        last = it
                        store.lastName = it.trim()
                    }
                    Text("Tap your name to edit it", color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Stat("$open", "open", Modifier.weight(1f))
                Stat("$done", "done", Modifier.weight(1f))
                Stat("${store.notes.size}", "notes", Modifier.weight(1f))
            }
        }

        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
                .background(Color.White)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .imePadding()
                .padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Section("Spaces")
            Spaces.forEachIndexed { i, s ->
                val tasks = store.tasks.count { it.space == i && !it.done }
                val notes = store.notes.count { it.space == i }
                val projects = store.projectsIn(i).size
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(s.bg)
                        .clickable(onClickLabel = "Open ${s.name} settings") { onOpenSpace(i) }
                        .padding(start = 14.dp, end = 10.dp, top = 12.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(Modifier.size(14.dp).background(s.main, CircleShape))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(s.name, color = s.dark, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                            Text("$tasks tasks · $notes notes" + if (projects > 0) " · $projects proj." else "", color = Ink.Muted, fontSize = 13.sp)
                        }
                        Text(
                            s.prompt.ifBlank { "No prompt yet" },
                            color = if (s.prompt.isBlank()) Ink.Faint else Ink.Muted, fontSize = 13.sp, maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                    }
                    Icon(AppIcons.ChevronRight, null, tint = Ink.Faint, modifier = Modifier.size(18.dp))
                }
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .border(1.dp, Ink.Line, RoundedCornerShape(16.dp))
                    .clickable(role = Role.Button) {
                        // the first colour no space uses yet
                        val used = Spaces.map { it.palette }.toSet()
                        val palette = Palettes.indices.firstOrNull { it !in used } ?: (Spaces.size % Palettes.size)
                        onOpenSpace(store.addSpace("New space", palette))
                    }
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(AppIcons.Plus, null, tint = Ink.Text, modifier = Modifier.size(18.dp))
                Text("New space", color = Ink.Text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            }

            Spacer(Modifier.height(8.dp))
            Section("Pallino Cloud")
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Ink.Chip)
                    .toggleable(value = store.cloudConnected, role = Role.Switch) { store.cloudConnected = it }
                    .padding(start = 14.dp, end = 10.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Connected (demo)", color = Ink.Text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                    Text(
                        "Meetings send their transcript to the remote AI for tasks and minutes. Off: the app stays fully offline and Meeting is hidden.",
                        color = Ink.Muted, fontSize = 13.sp, lineHeight = 18.sp,
                    )
                }
                Switch(
                    checked = store.cloudConnected,
                    onCheckedChange = null,
                    colors = SwitchDefaults.colors(checkedTrackColor = Ink.Neutral, checkedThumbColor = Color.White),
                )
            }

            Spacer(Modifier.height(8.dp))
            Section("Add screen")
            SettingSwitch(
                "Tiles under the task",
                "Date, Priority, Project, Preview, Deadline, Tags… Typing the shortcuts still works when off.",
                store.showTaskTiles,
            ) { store.showTaskTiles = it }
            SettingSwitch("Tiles under the note", "Preview and Project. Both stay in the bar above the keyboard.", store.showNoteTiles) { store.showNoteTiles = it }

            Spacer(Modifier.height(8.dp))
            Section("Toolbar while typing a task")
            Row(Modifier.fillMaxWidth().background(Ink.Chip, RoundedCornerShape(16.dp)).padding(4.dp)) {
                listOf(false to "A · scrolling row", true to "B · tiles on top").forEach { (top, label) ->
                    val on = store.toolbarTop == top
                    Box(
                        Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (on) Color.White else Color.Transparent)
                            .clickable(role = Role.RadioButton) { store.toolbarTop = top }
                            .semantics { contentDescription = if (on) "$label, selected" else label },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(label, color = Ink.Text, fontSize = 14.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium)
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Section("Data")
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Ink.Chip)
                    .clickable(role = Role.Button) { exporter.saveZip("pallino-notes.zip", notesZip(store.notes, store.tasks) { store.project(it)?.name }) }
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(AppIcons.Export, null, tint = Ink.Text, modifier = Modifier.size(20.dp))
                Column(Modifier.weight(1f)) {
                    Text("Export all notes", color = Ink.Text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                    Text("A .zip with one Markdown file per note: title, tags and linked tasks on top", color = Ink.Muted, fontSize = 13.sp, lineHeight = 18.sp)
                }
            }
            ActionRow(AppIcons.Export, "Export backup", "One .json file with every task, note and preference") {
                exporter.saveJson("pallino-backup-${LocalDate.now()}.json", Backup.write(store))
            }
            ActionRow(AppIcons.Import, "Import", "A Pallino backup (.json) replaces everything; notes (.md or .zip) are added to ${Spaces[store.space].name}") {
                exporter.openFile { name, bytes -> importFile(store, toaster, name, bytes) { pendingBackup = it } }
            }
            ActionRow(AppIcons.Trash, "Erase all data", "Deletes tasks, notes and preferences from this phone", danger = true) {
                confirmErase = true
            }

            Spacer(Modifier.height(8.dp))
            Section("Demo")
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Ink.Chip)
                    .clickable(role = Role.Button) { confirmReset = true }
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(AppIcons.Undo, null, tint = Ink.Text, modifier = Modifier.size(20.dp))
                Column(Modifier.weight(1f)) {
                    Text("Reset demo data", color = Ink.Text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                    Text("Puts back the sample spaces, projects, tasks and notes", color = Ink.Muted, fontSize = 13.sp)
                }
            }
            Text(
                "Pallino · prototype 0.11\nEverything is saved on this phone (SQLite). Pallino Cloud is simulated.",
                color = Ink.Faint, fontSize = 12.sp, lineHeight = 17.sp, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
            )
        }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Reset demo data?") },
            text = { Text("Your spaces, projects, tasks and notes are replaced with the sample ones.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmReset = false
                    store.resetDemo()
                    toaster.show("Demo data restored")
                }) { Text("Reset") }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel") } },
        )
    }

    if (confirmErase) {
        AlertDialog(
            onDismissRequest = { confirmErase = false },
            title = { Text("Erase all data?") },
            text = { Text("Every task, note and preference on this phone is deleted. Export a backup first if you want to keep them.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmErase = false
                    store.eraseAll()
                }) { Text("Erase", color = Ink.Danger) }
            },
            dismissButton = { TextButton(onClick = { confirmErase = false }) { Text("Cancel") } },
        )
    }

    pendingBackup?.let { b ->
        AlertDialog(
            onDismissRequest = { pendingBackup = null },
            title = { Text("Restore this backup?") },
            text = {
                Text(
                    "${b.tasks.size} tasks and ${b.notes.size} notes" + (b.exportedAt.take(10).takeIf { it.isNotEmpty() }?.let { " from $it" } ?: "") +
                        ". What's on this phone now is replaced.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingBackup = null
                    store.replaceAll(b.tasks, b.notes, b.settings, b.spaces, b.projects)
                    first = store.firstName
                    last = store.lastName
                    toaster.show("Backup restored")
                }) { Text("Restore") }
            },
            dismissButton = { TextButton(onClick = { pendingBackup = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun SettingSwitch(title: String, sub: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Ink.Chip)
            .toggleable(value = on, role = Role.Switch, onValueChange = onChange)
            .padding(start = 14.dp, end = 10.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Ink.Text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Text(sub, color = Ink.Muted, fontSize = 13.sp, lineHeight = 18.sp)
        }
        Switch(
            checked = on,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(checkedTrackColor = Ink.Neutral, checkedThumbColor = Color.White),
        )
    }
}

@Composable
private fun NameField(value: String, hint: String, size: androidx.compose.ui.unit.TextUnit, ime: ImeAction, onIme: () -> Unit, onChange: (String) -> Unit) {
    BasicTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        textStyle = TextStyle(color = Color.White, fontSize = size, fontWeight = FontWeight.Bold),
        cursorBrush = SolidColor(Color.White),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ime),
        keyboardActions = KeyboardActions(onNext = { onIme() }, onDone = { onIme() }),
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = hint },
        decorationBox = { inner ->
            Box {
                if (value.isEmpty()) Text(hint, color = Color.White.copy(alpha = 0.6f), fontSize = size, fontWeight = FontWeight.Bold)
                inner()
            }
        },
    )
}

@Composable
private fun ActionRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, sub: String, danger: Boolean = false, onClick: () -> Unit) {
    val color = if (danger) Ink.Danger else Ink.Text
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Ink.Chip)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, null, tint = color, modifier = Modifier.size(20.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = color, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Text(sub, color = Ink.Muted, fontSize = 13.sp, lineHeight = 18.sp)
        }
    }
}

@Composable
private fun Stat(value: String, label: String, modifier: Modifier) {
    Column(
        modifier
            .background(Color.White.copy(alpha = 0.12f), RoundedCornerShape(18.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Text(value, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text(label, color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp)
    }
}

@Composable
private fun Section(text: String) {
    Text(text, color = Ink.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp))
}
