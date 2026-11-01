package com.gabriele.pallino.ui

import com.gabriele.pallino.ui.theme.*
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import android.text.format.DateFormat
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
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
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.gabriele.pallino.notify.Notifier
import java.time.LocalTime
import com.gabriele.pallino.notify.ReminderAlarms
import com.gabriele.pallino.data.AppStore
import com.gabriele.pallino.data.Backup
import com.gabriele.pallino.data.SwipeAction
import com.gabriele.pallino.logic.dictationLanguage
import com.gabriele.pallino.logic.dictationLanguages
import com.gabriele.pallino.logic.speechLanguageName
import com.gabriele.pallino.voice.phoneLocales
import com.gabriele.pallino.data.ThemeMode
import com.gabriele.pallino.data.Place
import com.gabriele.pallino.data.Spaces
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.spaceFor
import com.gabriele.pallino.logic.NoteFormat
import com.gabriele.pallino.logic.notesZip
import java.time.LocalDate

/** The profile: name, a few numbers, the spaces, the settings and the data on this phone. */
@Composable
fun ProfileScreen(store: AppStore, toaster: Toaster, onBack: () -> Unit, onOpenSpace: (SpaceId) -> Unit = {}) {
    val focus = LocalFocusManager.current
    var first by remember { mutableStateOf(store.firstName) }
    var last by remember { mutableStateOf(store.lastName) }
    var confirmErase by remember { mutableStateOf(false) }
    var showTrash by remember { mutableStateOf(false) }
    var showAutoBackups by remember { mutableStateOf(false) }
    var showNavigation by remember { mutableStateOf(false) }
    var showSpaceSchedules by remember { mutableStateOf(false) }
    var reordering by remember { mutableStateOf(false) }
    var exportNotes by remember { mutableStateOf(false) }
    var pendingBackup by remember { mutableStateOf<Backup.Contents?>(null) }
    // an automatic backup takes the place of what's here; an imported one is added to it
    var restoring by remember { mutableStateOf(false) }
    val exporter = rememberExporter(toaster)
    val open = store.tasks.count { !it.done }
    val done = store.tasks.count { it.done }
    // "0.14-beta (build 23)": which APK this is
    val context = LocalContext.current
    val version = remember { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "" }
    // the phone's settings can change these while the app is away: read them again when it comes back
    var permissionsSeen by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        permissionsSeen++
        onPauseOrDispose {}
    }
    val notificationsOn = remember(permissionsSeen) { Notifier.canNotify(context) }
    // the profile photo: Android's photo picker (no permission), saved small on the phone
    val scope = rememberCoroutineScope()
    var photoMenu by remember { mutableStateOf(false) }
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) { ProfilePhoto.save(context, uri) }
            if (!ok) toaster.show("Couldn't read that picture")
        }
    }
    fun choosePhoto() = pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    val exactOn = remember(permissionsSeen) { ReminderAlarms.exact(context) }

    val h = NeutralHeader
    Column(
        Modifier
            .fillMaxSize()
            .background(h.bg),
    ) {
        Column(
            Modifier
                .statusBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            RoundIconButton(AppIcons.Back, "Back", onBack, background = h.fill, tint = h.fg)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Box {
                    Box(
                        Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(h.strong)
                            .clickable(onClickLabel = if (ProfilePhoto.image == null) "Add a photo" else "Change or remove the photo") {
                                if (ProfilePhoto.image == null) choosePhoto() else photoMenu = true
                            }
                            .semantics { contentDescription = "Profile photo" },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (!ProfilePhotoImage(72.dp)) Text(store.initials, color = h.onStrong, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                    }
                    DropdownMenu(photoMenu, onDismissRequest = { photoMenu = false }) {
                        DropdownMenuItem(text = { Text("Change photo") }, onClick = { photoMenu = false; choosePhoto() })
                        DropdownMenuItem(text = { Text("Remove photo") }, onClick = { photoMenu = false; ProfilePhoto.remove(context) })
                    }
                }
                Column(Modifier.weight(1f)) {
                    NameField(first, "First name", h, 28.sp, ImeAction.Next, { focus.moveFocus(androidx.compose.ui.focus.FocusDirection.Down) }) {
                        first = it
                        if (it.isNotBlank()) store.firstName = it.trim()
                    }
                    NameField(last, "Last name", h, 22.sp, ImeAction.Done, { focus.clearFocus() }) {
                        last = it
                        store.lastName = it.trim()
                    }
                    Text("Tap your name to edit it, the circle for a photo", color = h.fg.copy(alpha = 0.7f), fontSize = 13.sp)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Stat("$open", "open", h, Modifier.weight(1f))
                Stat("$done", "done", h, Modifier.weight(1f))
                Stat("${store.notes.size}", "notes", h, Modifier.weight(1f))
            }
        }

        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
                .background(Ink.Surface)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .imePadding()
                .padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // the order here is the order of the dots on Add; "Reorder" swaps the arrow for up/down buttons
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { Section("Spaces") }
                if (Spaces.size > 1) {
                    Text(
                        if (reordering) "Done" else "Reorder", color = Ink.Text, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button) { reordering = !reordering }.padding(8.dp),
                    )
                }
            }
            Spaces.forEachIndexed { i, s ->
                val tasks = store.tasks.count { it.space == s.id && !it.done }
                val notes = store.notes.count { it.space == s.id }
                val projects = store.projectsIn(s.id).size
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(s.rowBg)
                        .clickable(enabled = !reordering, onClickLabel = "Open ${s.name} settings") { onOpenSpace(s.id) }
                        .padding(start = 14.dp, end = if (reordering) 4.dp else 10.dp, top = 12.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(Modifier.size(14.dp).background(s.main, CircleShape))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(s.name, color = s.ink, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                            Text("$tasks tasks · $notes notes" + if (projects > 0) " · $projects proj." else "", color = Ink.Muted, fontSize = 13.sp)
                        }
                        Text(
                            s.prompt.ifBlank { "No prompt yet" },
                            color = if (s.prompt.isBlank()) Ink.Faint else Ink.Muted, fontSize = 13.sp, maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                    }
                    if (reordering) {
                        RoundIconButton(
                            AppIcons.ChevronUp, "Move ${s.name} up", { store.moveSpace(i, i - 1) },
                            size = 40.dp, iconSize = 18.dp, background = Ink.Surface.copy(alpha = if (i > 0) 1f else 0.4f), tint = if (i > 0) s.ink else Ink.Faint,
                        )
                        RoundIconButton(
                            AppIcons.ChevronDown, "Move ${s.name} down", { store.moveSpace(i, i + 1) },
                            size = 40.dp, iconSize = 18.dp, background = Ink.Surface.copy(alpha = if (i < Spaces.lastIndex) 1f else 0.4f),
                            tint = if (i < Spaces.lastIndex) s.ink else Ink.Faint,
                        )
                    } else {
                        Icon(AppIcons.ChevronRight, null, tint = Ink.Faint, modifier = Modifier.size(18.dp))
                    }
                }
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .border(1.dp, Ink.Line, RoundedCornerShape(16.dp))
                    // a draft: the space is made only with Create on its page
                    .clickable(role = Role.Button) { onOpenSpace(NEW_SPACE) }
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(AppIcons.Plus, null, tint = Ink.Text, modifier = Modifier.size(18.dp))
                Text("New space", color = Ink.Text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            }

            Spacer(Modifier.height(8.dp))
            Section("Known locations")
            KnownLocations(store, toaster)

            Spacer(Modifier.height(8.dp))
            Section("Reminders")
            if (!notificationsOn) {
                ActionRow(AppIcons.Bell, "Notifications are off", "Reminders can't show. Tap to allow them in the phone's settings") {
                    context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                }
            }
            OptionsCard(
                "At a task's time",
                "A task with a day and a time reminds you, unless this is off. Others with ; when you write: ;30m, ;tomorrow 9am.",
                listOf(null to "Off", 0 to "On time", 10 to "10 min", 30 to "30 min"),
                store.reminderLead,
            ) { store.reminderLead = it }
            SummaryCard(
                "Morning summary", "Once a day: today's tasks, the overdue ones, and the deadlines of today and tomorrow.",
                store.summaryAt, LocalTime.of(8, 30),
            ) { store.summaryAt = it }
            SummaryCard(
                "Evening summary", "Once a day: what's still open today, tomorrow's tasks, and tomorrow's deadlines.",
                store.eveningAt, LocalTime.of(21, 0),
            ) { store.eveningAt = it }
            if (!exactOn && Build.VERSION.SDK_INT >= 31) {
                ActionRow(AppIcons.Clock, "Allow exact time", "Without it Android may show a reminder up to 10 minutes late") {
                    context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, "package:${context.packageName}".toUri()))
                }
            }

            Spacer(Modifier.height(8.dp))
            Section("Dictation")
            val phone = remember { phoneLocales() }
            val spoken = dictationLanguages(phone)
            OptionsCard(
                "Language",
                "The language you speak to Pallino in. The phone's speech recognizer does it: on the phone when the language is downloaded, else online.",
                spoken.map { it to speechLanguageName(it) },
                dictationLanguage(store.speechLanguage, phone),
                wrap = spoken.size > 3,
            ) { store.speechLanguage = it }

            Spacer(Modifier.height(8.dp))
            Section("Swipe on a task")
            val swipeOptions = SwipeAction.entries.map { it to it.label }
            OptionsCard("Swipe right", "In the task list, from left to right.", swipeOptions, store.swipeRight, wrap = true) { store.swipeRight = it }
            OptionsCard("Swipe left", "From right to left. Pick a day and Deadline open the calendar.", swipeOptions, store.swipeLeft, wrap = true) { store.swipeLeft = it }

            Spacer(Modifier.height(8.dp))
            Section("Appearance")
            OptionsCard(
                "Theme",
                "Light or dark lists, sheets and menus; headers keep their space's colour. System follows the phone.",
                listOf(ThemeMode.System to "System", ThemeMode.Light to "Light", ThemeMode.Dark to "Dark"),
                store.theme,
            ) { store.theme = it }
            SettingSwitch(
                "Low colour",
                "Grey headers instead of the space's colour. Its name, dots and main buttons keep the colour.",
                store.lowColour,
            ) { store.lowColour = it }

            Spacer(Modifier.height(8.dp))
            Section("Navigation")
            ActionRow(AppIcons.Sliders, "Navigation bar", "Reorder tabs or choose which ones to show") { showNavigation = true }

            Spacer(Modifier.height(8.dp))
            Section("Quick toggles on Add")
            SettingSwitch(
                "Under the text",
                "Preview and Project, for tasks and notes. Everything else is typed: tomorrow 5pm, !!!, #tag, &project.",
                store.showAddTiles,
            ) { store.showAddTiles = it }
            SettingSwitch(
                "Above the keyboard",
                "Preview and Project in one row while you type. Suggestions for & show up anyway.",
                store.showKeyboardBar,
            ) { store.showKeyboardBar = it }

            Spacer(Modifier.height(8.dp))
            Section("Data")
            ActionRow(AppIcons.Export, "Export all notes", "A .zip with one file per note: Markdown for other apps, or Pallino to keep everything") {
                exportNotes = true
            }
            ActionRow(AppIcons.Export, "Export backup", "One .json file with every task, note and preference") {
                exporter.saveJson("pallino-backup-${LocalDate.now()}.json", Backup.write(store))
            }
            ActionRow(AppIcons.Import, "Import", "A Pallino backup (.json) is added to what's here; notes (.md, .pallino or a .zip of them) to ${spaceFor(store.space).name}") {
                exporter.openFile { name, bytes ->
                    importFile(store, toaster, name, bytes) {
                        restoring = false
                        pendingBackup = it
                    }
                }
            }
            SettingSwitch(
                "Automatic backup",
                "Once a day, as Pallino opens: a full backup on this phone, the last 7 kept. Export backup for a copy elsewhere.",
                store.autoBackup,
            ) { store.autoBackup = it }
            ActionRow(AppIcons.History, "Automatic backups", "Restore one from the last 7 days") { showAutoBackups = true }
            ActionRow(
                AppIcons.Trash, "Trash",
                if (store.trash.isEmpty()) "Empty. What you delete stays 30 days, to put it back"
                else "${store.trash.size} deleted " + (if (store.trash.size == 1) "thing" else "things") + ", each kept 30 days",
            ) { showTrash = true }
            ActionRow(AppIcons.Trash, "Erase all data", "Deletes everything on this phone: tasks, notes, spaces, projects, places and preferences", danger = true) {
                confirmErase = true
            }

            Spacer(Modifier.height(8.dp))
            Section("Labs")
            SettingSwitch(
                "Orari di space (experimental)",
                "Open a space by weekday and time. Task notifications always take precedence.",
                store.spaceOpening.enabled,
            ) { store.spaceOpening = store.spaceOpening.copy(enabled = it) }
            ActionRow(AppIcons.Clock, "Configure space schedules", "${store.spaceOpening.rules.size} schedules · optional local habit learning") { showSpaceSchedules = true }
            SettingSwitch(
                "Shared space navigation (experimental)",
                "Space dots on Tasks, Notes and Focus too. Your selection follows you between tabs; All spaces is available in the overviews. Turn off to return to separate selections.",
                store.sharedSpaceNavigation,
            ) { store.sharedSpaceNavigation = it }
            SettingSwitch(
                "Pallino Cloud (simulated)",
                "Not part of the offline beta. Turns on Meeting on Add, with a recorded sample instead of real transcription and AI.",
                store.cloudConnected,
            ) { store.cloudConnected = it }

            Text(
                "Pallino $version · offline\nEverything is saved on this phone (SQLite). Nothing is sent anywhere unless you export it.",
                color = Ink.Faint, fontSize = 12.sp, lineHeight = 17.sp, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
            )
        }
    }

    if (showSpaceSchedules) SpaceSchedulesSheet(store, toaster) { showSpaceSchedules = false }

    if (showNavigation) NavigationSettingsSheet(
        preferences = store.navigation, onChange = { store.navigation = it }, onDismiss = { showNavigation = false },
    )

    if (exportNotes) {
        fun export(format: NoteFormat) {
            exportNotes = false
            exporter.saveZip("pallino-notes-${format.ext}.zip", notesZip(store.notes, store.tasks, format) { store.project(it)?.name })
        }
        AlertDialog(
            onDismissRequest = { exportNotes = false },
            title = { Text("Export all notes") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FormatChoice("Markdown (.md)", "For other apps: the title and the text, without Pallino's extras (highlight, underline, tags, project).") {
                        export(NoteFormat.Markdown)
                    }
                    FormatChoice("Pallino (.pallino)", "Everything, to import back: title, project, tags, linked tasks and the text as written.") {
                        export(NoteFormat.Pallino)
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { exportNotes = false }) { Text("Cancel") } },
        )
    }

    if (confirmErase) {
        AlertDialog(
            onDismissRequest = { confirmErase = false },
            title = { Text("Erase all data?") },
            text = { Text("Every task, note, space, project, place and preference on this phone is deleted, and the trash is emptied. The automatic backups stay, to restore one if you change your mind.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmErase = false
                    store.eraseAll()
                    ProfilePhoto.remove(context)
                }) { Text("Erase", color = Ink.Danger) }
            },
            dismissButton = { TextButton(onClick = { confirmErase = false }) { Text("Cancel") } },
        )
    }

    if (showTrash) TrashDialog(store, toaster) { showTrash = false }
    if (showAutoBackups) {
        AutoBackupsDialog(onRestore = {
            showAutoBackups = false
            restoring = true
            pendingBackup = it
        }) { showAutoBackups = false }
    }

    pendingBackup?.let { b ->
        AlertDialog(
            onDismissRequest = { pendingBackup = null },
            title = { Text(if (restoring) "Restore this backup?" else "Import these tasks and notes?") },
            text = {
                // the demo has no date: it isn't a backup of anyone's phone
                val what = "${b.tasks.size} tasks and ${b.notes.size} notes" +
                    (b.exportedAt.take(10).takeIf { it.isNotEmpty() && b.settings != null }?.let { " from $it" } ?: "") + ", with their spaces and projects"
                Text(
                    if (restoring) "$what. What's on this phone now is replaced, preferences too."
                    else "$what, are added to what's on this phone. Nothing here is deleted, and your preferences stay.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingBackup = null
                    if (restoring) {
                        store.replaceAll(b.tasks, b.notes, b.settings, b.spaces, b.projects, b.places)
                        first = store.firstName
                        last = store.lastName
                        toaster.show("Backup restored")
                    } else addBackup(store, toaster, b)
                }) { Text(if (restoring) "Restore" else "Import") }
            },
            dismissButton = { TextButton(onClick = { pendingBackup = null }) { Text("Cancel") } },
        )
    }
}

/**
 * Places the user goes often. "at Main library" in a task is then recognised as a whole, and the task editor
 * offers them as choices.
 */
@Composable
private fun KnownLocations(store: AppStore, toaster: Toaster) {
    var newPlace by remember { mutableStateOf("") }
    var renaming by remember { mutableStateOf<Place?>(null) }
    fun add() {
        val n = newPlace.trim()
        if (n.isEmpty()) return
        if (store.addPlace(n)) newPlace = "" else toaster.show("“$n” is already there")
    }
    Text(
        "Write “at ${store.places.firstOrNull()?.name ?: "Main library"}” in a task and Pallino knows the place, even with more than one word.",
        color = Ink.Muted, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(horizontal = 4.dp),
    )
    store.places.forEach { p ->
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Ink.Chip)
                .clickable(onClickLabel = "Rename ${p.name}") { renaming = p }
                .padding(start = 14.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(AppIcons.Place, null, tint = Ink.Text, modifier = Modifier.size(20.dp))
            Text(p.name, color = Ink.Text, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            RoundIconButton(AppIcons.Trash, "Remove ${p.name}", { store.deletePlace(p.id) }, background = Color.Transparent, tint = Ink.Muted)
        }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, Ink.Line, RoundedCornerShape(16.dp))
            .padding(start = 14.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(AppIcons.Plus, null, tint = Ink.Muted, modifier = Modifier.size(18.dp))
        BasicTextField(
            value = newPlace,
            onValueChange = { newPlace = it },
            singleLine = true,
            textStyle = TextStyle(color = Ink.Text, fontSize = 16.sp),
            cursorBrush = SolidColor(Ink.Text),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { add() }),
            modifier = Modifier.weight(1f).padding(vertical = 16.dp).semantics { contentDescription = "New known location" },
            decorationBox = { inner ->
                Box {
                    if (newPlace.isEmpty()) Text("Add a place", color = Ink.Faint, fontSize = 16.sp)
                    inner()
                }
            },
        )
        if (newPlace.isNotBlank()) RoundIconButton(AppIcons.Plus, "Add place", { add() }, size = 40.dp, iconSize = 18.dp, background = Ink.Accent, tint = Ink.OnAccent)
    }
    renaming?.let { p ->
        var text by remember(p.id) { mutableStateOf(p.name) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("Rename place") },
            text = { OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
            confirmButton = {
                TextButton(onClick = {
                    store.renamePlace(p.id, text)
                    renaming = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun FormatChoice(title: String, sub: String, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Ink.Chip)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Text(title, color = Ink.Text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
        Text(sub, color = Ink.Muted, fontSize = 13.sp, lineHeight = 18.sp)
    }
}

/** A setting with a few options side by side, the chosen one filled; with [wrap], as many as there are, on more lines. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> OptionsCard(title: String, sub: String, options: List<Pair<T, String>>, current: T, wrap: Boolean = false, onPick: (T) -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Ink.Chip)
            .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column {
            Text(title, color = Ink.Text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Text(sub, color = Ink.Muted, fontSize = 13.sp, lineHeight = 18.sp)
        }
        if (wrap) {
            FlowRow(
                Modifier.fillMaxWidth().selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                options.forEach { (value, label) ->
                    val on = current == value
                    Box(
                        Modifier
                            .height(40.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(if (on) Ink.Accent else Ink.Surface)
                            .selectable(selected = on, role = Role.RadioButton) { onPick(value) }
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(label, color = if (on) Ink.OnAccent else Ink.Text, fontSize = 14.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
                    }
                }
            }
            return@Column
        }
        Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { (value, label) ->
                val on = current == value
                Box(
                    Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(if (on) Ink.Accent else Ink.Surface)
                        .selectable(selected = on, role = Role.RadioButton) { onPick(value) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, color = if (on) Ink.OnAccent else Ink.Text, fontSize = 14.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
                }
            }
        }
    }
}

/** A summary: a switch, and when it's on, its time, picked on the clock ([default] when switched on). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SummaryCard(title: String, sub: String, at: LocalTime?, default: LocalTime, onChange: (LocalTime?) -> Unit) {
    val context = LocalContext.current
    var picking by remember { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Ink.Chip),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .toggleable(value = at != null, role = Role.Switch) { on -> onChange(if (on) default else null) }
                .padding(start = 14.dp, end = 10.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, color = Ink.Text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                Text(sub, color = Ink.Muted, fontSize = 13.sp, lineHeight = 18.sp)
            }
            Switch(
                checked = at != null,
                onCheckedChange = null,
                colors = SwitchDefaults.colors(checkedTrackColor = Ink.Accent, checkedThumbColor = Ink.OnAccent),
            )
        }
        if (at != null) {
            Pill(
                onClick = { picking = true },
                background = Ink.Surface,
                height = 44.dp,
                startPad = 12.dp,
                endPad = 14.dp,
                modifier = Modifier
                    .padding(start = 14.dp, bottom = 14.dp)
                    .semantics { contentDescription = "$title at ${timeLabel(at)}. Change the time" },
            ) {
                Icon(AppIcons.Clock, null, tint = Ink.Text, modifier = Modifier.size(18.dp))
                Text(timeLabel(at), color = Ink.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text("Change", color = Ink.Muted, fontSize = 14.sp)
            }
        }
    }
    if (picking && at != null) {
        val state = rememberTimePickerState(initialHour = at.hour, initialMinute = at.minute, is24Hour = DateFormat.is24HourFormat(context))
        AlertDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(onClick = {
                    onChange(LocalTime.of(state.hour, state.minute))
                    picking = false
                }) { Text("Set") }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text("Cancel") } },
            text = { TimePicker(state = state) },
        )
    }
}

/** "8:30", "20:05". */
private fun timeLabel(t: LocalTime) = "%d:%02d".format(t.hour, t.minute)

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
            colors = SwitchDefaults.colors(checkedTrackColor = Ink.Accent, checkedThumbColor = Ink.OnAccent),
        )
    }
}

@Composable
private fun NameField(value: String, hint: String, h: Header, size: androidx.compose.ui.unit.TextUnit, ime: ImeAction, onIme: () -> Unit, onChange: (String) -> Unit) {
    BasicTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        textStyle = TextStyle(color = h.fg, fontSize = size, fontWeight = FontWeight.Bold),
        cursorBrush = SolidColor(h.fg),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ime),
        keyboardActions = KeyboardActions(onNext = { onIme() }, onDone = { onIme() }),
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = hint },
        decorationBox = { inner ->
            Box {
                if (value.isEmpty()) Text(hint, color = h.fg.copy(alpha = 0.6f), fontSize = size, fontWeight = FontWeight.Bold)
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
private fun Stat(value: String, label: String, h: Header, modifier: Modifier) {
    Column(
        modifier
            .background(h.fill, RoundedCornerShape(18.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Text(value, color = h.fg, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text(label, color = h.fg.copy(alpha = 0.8f), fontSize = 13.sp)
    }
}

@Composable
private fun Section(text: String) {
    Text(text, color = Ink.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp))
}
