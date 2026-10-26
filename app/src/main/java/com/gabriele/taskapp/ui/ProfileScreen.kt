package com.gabriele.taskapp.ui

import androidx.compose.foundation.background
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
import com.gabriele.taskapp.data.Ink
import com.gabriele.taskapp.data.Spaces
import com.gabriele.taskapp.logic.notesZip

/** A simple profile: name, a few numbers, the spaces, and the prototype's settings. */
@Composable
fun ProfileScreen(store: AppStore, toaster: Toaster, onBack: () -> Unit) {
    val focus = LocalFocusManager.current
    var name by remember { mutableStateOf(store.profileName) }
    var confirmReset by remember { mutableStateOf(false) }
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
                    Text(name.trim().take(1).uppercase().ifEmpty { "?" }, color = Ink.Neutral, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                }
                Column(Modifier.weight(1f)) {
                    BasicTextField(
                        value = name,
                        onValueChange = {
                            name = it
                            if (it.isNotBlank()) store.profileName = it.trim()
                        },
                        singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold),
                        cursorBrush = SolidColor(Color.White),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { contentDescription = "Your name" },
                        decorationBox = { inner ->
                            Box {
                                if (name.isEmpty()) Text("Your name", color = Color.White.copy(alpha = 0.6f), fontSize = 28.sp, fontWeight = FontWeight.Bold)
                                inner()
                            }
                        },
                    )
                    Text("Tap your name to change it", color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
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
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(s.bg, RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(Modifier.size(14.dp).background(s.main, CircleShape))
                    Text(s.name, color = s.dark, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                    Text("$tasks tasks · $notes notes", color = Ink.Muted, fontSize = 13.sp)
                }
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
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Ink.Chip)
                    .toggleable(value = store.showTaskTiles, role = Role.Switch) { store.showTaskTiles = it }
                    .padding(start = 14.dp, end = 10.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Quick options under the task field", color = Ink.Text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                    Text("Date, Priority, Deadline, Tags… Typing them still works when off.", color = Ink.Muted, fontSize = 13.sp, lineHeight = 18.sp)
                }
                Switch(
                    checked = store.showTaskTiles,
                    onCheckedChange = null,
                    colors = SwitchDefaults.colors(checkedTrackColor = Ink.Neutral, checkedThumbColor = Color.White),
                )
            }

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
            Section("Export")
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Ink.Chip)
                    .clickable(role = Role.Button) { exporter.saveZip("pallino-notes.zip", notesZip(store.notes, store.tasks)) }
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
                    Text("Puts back the sample tasks and notes", color = Ink.Muted, fontSize = 13.sp)
                }
            }
            Text(
                "Pallino · prototype 0.8\nEverything is saved on this phone (SQLite). Pallino Cloud is simulated.",
                color = Ink.Faint, fontSize = 12.sp, lineHeight = 17.sp, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
            )
        }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Reset demo data?") },
            text = { Text("Your tasks and notes are replaced with the sample ones.") },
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
