package com.gabriele.pallino.ui.profile

import com.gabriele.pallino.ui.common.rememberCollapsingHeaderState
import com.gabriele.pallino.ui.common.collapsible
import androidx.compose.ui.input.nestedscroll.nestedScroll
import com.gabriele.pallino.ui.ai.LocalModelsCard
import com.gabriele.pallino.data.ai.LocalModel
import com.gabriele.pallino.data.ai.AiStep
import com.gabriele.pallino.data.ai.ExtractionMode
import com.gabriele.pallino.ui.ai.AiKeyDialog
import com.gabriele.pallino.ui.ai.CLOUD_MODEL_NAME
import com.gabriele.pallino.ui.ai.cloudSwitchDescription
import com.gabriele.pallino.ui.ai.cloudSwitchTitle
import com.gabriele.pallino.ui.ai.displayName
import com.gabriele.pallino.data.settings.DayParts
import com.gabriele.pallino.data.settings.DayPart
import com.gabriele.pallino.ui.*
import com.gabriele.pallino.ui.theme.*
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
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
import androidx.compose.ui.text.font.FontFamily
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
import com.gabriele.pallino.data.Backup
import com.gabriele.pallino.data.SwipeAction
import com.gabriele.pallino.logic.dictationLanguage
import com.gabriele.pallino.logic.dictationLanguages
import com.gabriele.pallino.logic.speechLanguageName
import com.gabriele.pallino.voice.phoneLocales
import com.gabriele.pallino.data.ThemeMode
import com.gabriele.pallino.data.settings.NoteFont
import com.gabriele.pallino.data.settings.ColourMode
import com.gabriele.pallino.data.settings.UiSize
import com.gabriele.pallino.data.Place
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.account.CloudAccount
import com.gabriele.pallino.data.settings.AppSettings
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gabriele.pallino.ui.common.EntryScope
import com.gabriele.pallino.ui.spaces.NEW_SPACE
import com.gabriele.pallino.ui.spaces.SPACES_FULL
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import com.gabriele.pallino.logic.NoteFormat
import com.gabriele.pallino.logic.notesZip
import java.time.LocalDate

/** The profile: name, a few numbers, the spaces, the settings and the data on this phone. */
@Composable
fun ProfileRoute(factory: ViewModelProvider.Factory, toaster: Toaster, onBack: () -> Unit, onOpenSpace: (SpaceId) -> Unit = {}, onOpenAccount: () -> Unit = {},
    onJoinSpace: () -> Unit = {}, onOpenKeys: () -> Unit = {}) =
    // its dialogs (a backup waiting to be confirmed) go when Profile is left
    EntryScope("profile") {
        val viewModel: ProfileViewModel = viewModel(factory = factory)
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        // the page fades in once its data is there, rather than appearing all at once after a blank screen
        AnimatedVisibility(!state.isLoading, enter = fadeIn()) {
            ProfileScreen(state, viewModel, toaster, onBack, onOpenSpace, onOpenAccount, onJoinSpace, onOpenKeys)
        }
    }

@Composable
fun ProfileScreen(
    state: ProfileUiState, viewModel: ProfileViewModel, toaster: Toaster, onBack: () -> Unit, onOpenSpace: (SpaceId) -> Unit = {},
    onOpenAccount: () -> Unit = {},
    /** Joining a shared space with an invitation's link (the root of the UI asks for it). */
    onJoinSpace: () -> Unit = {},
    /** The API keys of the Pallino Cloud account. */
    onOpenKeys: () -> Unit = {},
) {
    val focus = LocalFocusManager.current
    val settings = state.settings
    fun change(f: (AppSettings) -> AppSettings) = viewModel.onAction(ProfileAction.Settings(f))
    var confirmErase by remember { mutableStateOf(false) }
    var showTrash by remember { mutableStateOf(false) }
    var showAutoBackups by remember { mutableStateOf(false) }
    var showNavigation by remember { mutableStateOf(false) }
    var showSpaceSchedules by remember { mutableStateOf(false) }
    var reordering by remember { mutableStateOf(false) }
    var exportNotes by remember { mutableStateOf(false) }
    var signingIn by remember { mutableStateOf(false) }
    var deletingCloudAccount by remember { mutableStateOf(false) }
    var editingAiKey by remember { mutableStateOf(false) }
    val exporter = rememberExporter(toaster)
    val open = state.openTasks
    val done = state.doneTasks
    // "0.15.0+build.123": which APK this is
    val context = LocalContext.current
    val version = remember { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "" }
    // the phone's settings can change these while the app is away: read them again when it comes back
    var permissionsSeen by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        permissionsSeen++
        viewModel.onAction(ProfileAction.CalendarAccessChecked)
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
    val collapsing = rememberCollapsingHeaderState()
    Column(
        Modifier
            .fillMaxSize()
            .background(h.bg)
            .nestedScroll(collapsing.connection),
    ) {
        Column(
            Modifier
                .statusBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            RoundIconButton(AppIcons.Back, "Back", onBack, background = h.fill, tint = h.fg)
            // the photo, the name and the counts go up as the page scrolls; Back stays
            Column(Modifier.collapsible(collapsing), verticalArrangement = Arrangement.spacedBy(16.dp)) {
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
                            if (!ProfilePhotoImage(72.dp)) Text(settings.initials, color = h.onStrong, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                        }
                        DropdownMenu(photoMenu, onDismissRequest = { photoMenu = false }) {
                            DropdownMenuItem(text = { Text("Change photo") }, onClick = { photoMenu = false; choosePhoto() })
                            DropdownMenuItem(text = { Text("Remove photo") }, onClick = { photoMenu = false; ProfilePhoto.remove(context) })
                        }
                    }
                    // the name is changed in the profile page, with Pallino Cloud
                    Column(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(role = Role.Button, onClickLabel = "Open the profile", onClick = onOpenAccount),
                    ) {
                        Text(settings.firstName, color = h.title, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                        if (settings.lastName.isNotBlank()) Text(settings.lastName, color = h.title, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Stat("$open", "open", h, Modifier.weight(1f))
                    Stat("$done", "done", h, Modifier.weight(1f))
                    Stat("${state.notes}", "notes", h, Modifier.weight(1f))
                }
            }
        }

        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
                .background(Ink.Surface)
                // outside the scroll: what can be seen ends at the keyboard, and the field being typed in comes into it
                .imePadding()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // the order here is the order of the dots on Add; "Reorder" swaps the arrow for up/down buttons
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { Section("Spaces") }
                if (state.spaces.size > 1) {
                    Text(
                        if (reordering) "Done" else "Reorder", color = Ink.Text, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button) { reordering = !reordering }.padding(8.dp),
                    )
                }
            }
            state.spaces.forEachIndexed { i, s ->
                val counts = state.counts[s.id] ?: SpaceCounts()
                val tasks = counts.openTasks
                val notes = counts.notes
                val projects = counts.projects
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
                            AppIcons.ChevronUp, "Move ${s.name} up", { viewModel.onAction(ProfileAction.SpaceMoved(i, i - 1)) },
                            size = 40.dp, iconSize = 18.dp, background = Ink.Surface.copy(alpha = if (i > 0) 1f else 0.4f), tint = if (i > 0) s.ink else Ink.Faint,
                        )
                        RoundIconButton(
                            AppIcons.ChevronDown, "Move ${s.name} down", { viewModel.onAction(ProfileAction.SpaceMoved(i, i + 1)) },
                            size = 40.dp, iconSize = 18.dp, background = Ink.Surface.copy(alpha = if (i < state.spaces.lastIndex) 1f else 0.4f),
                            tint = if (i < state.spaces.lastIndex) s.ink else Ink.Faint,
                        )
                    } else {
                        Icon(AppIcons.ChevronRight, null, tint = Ink.Faint, modifier = Modifier.size(18.dp))
                    }
                }
            }
            // at most MAX_SPACES: with them all made, the row is faint and says why when tapped
            val newSpaceColor = if (state.canAddSpace) Ink.Text else Ink.Faint
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .border(1.dp, Ink.Line, RoundedCornerShape(16.dp))
                    // a draft: the space is made only with Create on its page
                    .clickable(role = Role.Button) { if (state.canAddSpace) onOpenSpace(NEW_SPACE) else toaster.show(SPACES_FULL) }
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(AppIcons.Plus, null, tint = newSpaceColor, modifier = Modifier.size(18.dp))
                Text("New space", color = newSpaceColor, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            }

            Spacer(Modifier.height(8.dp))
            Section("Known locations")
            KnownLocations(state.places, viewModel::onAction)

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
                settings.reminderLead,
            ) { change { s -> s.copy(reminderLead = it) } }
            SummaryCard(
                "Morning summary", "Once a day: today's tasks, the overdue ones, and the deadlines of today and tomorrow.",
                settings.summaryAt, LocalTime.of(8, 30),
            ) { change { s -> s.copy(summaryAt = it) } }
            SummaryCard(
                "Evening summary", "Once a day: what's still open today, tomorrow's tasks, and tomorrow's deadlines.",
                settings.eveningAt, LocalTime.of(21, 0),
            ) { change { s -> s.copy(eveningAt = it) } }
            if (!exactOn && Build.VERSION.SDK_INT >= 31) {
                ActionRow(AppIcons.Clock, "Allow exact time", "Without it Android may show a reminder up to 10 minutes late") {
                    context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, "package:${context.packageName}".toUri()))
                }
            }

            if (state.calendarsAvailable) {
                Spacer(Modifier.height(8.dp))
                Section("Timeline")
                TimelineCalendarsCard(
                    state.calendarAccess, state.phoneCalendars, settings.timelineCalendars,
                    onAccessChanged = { viewModel.onAction(ProfileAction.CalendarAccessChecked) },
                    onShown = { id, on -> viewModel.onAction(ProfileAction.CalendarShown(id, on)) },
                )
            }

            Spacer(Modifier.height(8.dp))
            Section("Dictation")
            val phone = remember { phoneLocales() }
            val spoken = dictationLanguages(phone)
            OptionsCard(
                "Language",
                "The language you speak to Pallino in. The phone's speech recognizer does it: on the phone when the language is downloaded, else online.",
                spoken.map { it to speechLanguageName(it) },
                dictationLanguage(settings.speechLanguage, phone),
                wrap = spoken.size > 3,
            ) { change { s -> s.copy(speechLanguage = it) } }

            Spacer(Modifier.height(8.dp))
            Section("Swipe on a task")
            val swipeOptions = SwipeAction.entries.map { it to it.label }
            OptionsCard("Swipe left", "From right to left; from left to right opens the menu. Pick a day and Deadline open the calendar.", swipeOptions, settings.swipeLeft, wrap = true) { change { s -> s.copy(swipeLeft = it) } }

            Spacer(Modifier.height(8.dp))
            Section("Focus and Timeline")
            SettingSwitch(
                "Tasks assigned to others",
                "In the spaces you own, Focus and Timeline show the tasks assigned to someone else too. In a space " +
                    "someone else shares with you, they show only yours and those of nobody.",
                settings.othersTasks,
            ) { change { s -> s.copy(othersTasks = it) } }

            Spacer(Modifier.height(8.dp))
            Section("Appearance")
            OptionsCard(
                "Theme",
                "Light or dark lists, sheets and menus; headers keep their space's colour. System follows the phone.",
                listOf(ThemeMode.System to "System", ThemeMode.Light to "Light", ThemeMode.Dark to "Dark"),
                settings.theme,
            ) { change { s -> s.copy(theme = it) } }
            OptionsCard(
                "Note font",
                "The title and text of notes, written and read. Code is always in JetBrains Mono.",
                NoteFont.entries.map { it to it.label },
                settings.noteFont,
                wrap = true,
                fontOf = { it.family },
            ) { change { s -> s.copy(noteFont = it) } }
            OptionsCard(
                "Colour",
                "Low: grey headers, the space's colour on its name, dots and main buttons. High: headers in the space's colour, " +
                    "an open note on the grey with an edge in it, as on the web. Extra high: the open note in the space's colour too.",
                listOf(ColourMode.Low to "Low", ColourMode.High to "High", ColourMode.Extra to "Extra high"),
                settings.colour,
            ) { change { s -> s.copy(colour = it) } }
            OptionsCard(
                "Size",
                "Small makes the titles at the top of the screens and of a note smaller, with the chips closer, so more of the lists and the text is seen.",
                listOf(UiSize.Standard to "Standard", UiSize.Small to "Small"),
                settings.size,
            ) { change { s -> s.copy(size = it) } }
            // the wallpaper's colours exist from Android 12: before it the switch would do nothing, so it isn't shown
            if (WallpaperColours.supported) {
                SettingSwitch(
                    "Material You",
                    "Lists, sheets, menus and the Focus and Profile header take their colours from your wallpaper. Spaces keep their own.",
                    settings.materialYou,
                ) { change { s -> s.copy(materialYou = it) } }
            }

            Spacer(Modifier.height(8.dp))
            Section("Navigation")
            ActionRow(AppIcons.Sliders, "Navigation bar", "Reorder the tabs, or hide Focus") { showNavigation = true }
            SettingSwitch(
                "Pull down for Search",
                "A pull down at the top of a page opens Search. Off, Search opens only from its button at the top.",
                settings.pullToSearch,
            ) { change { s -> s.copy(pullToSearch = it) } }

            Spacer(Modifier.height(8.dp))
            Section("Add")
            SettingSwitch(
                "Keyboard on Add",
                "Add opens ready to write a task, with the keyboard up: from the +, and from the New task shortcut and widget.",
                settings.keyboardOnAdd,
            ) { change { s -> s.copy(keyboardOnAdd = it) } }
            // Quick toggles and their order are put away for now, with the tiles they were made for: Add keeps what
            // was set (QuickTogglesSheet, QuickToggleOrderSheet bring them back)
            DayPartsCard(settings.dayParts) { change { s -> s.copy(dayParts = it) } }

            Spacer(Modifier.height(8.dp))
            Section("Task extraction")
            OptionsCard("Extraction mode", "All proposals are reviewed before any task is created.",
                listOf(ExtractionMode.Rules to "Rules", ExtractionMode.Ai to "AI"), settings.extractionMode,
            ) { change { s -> s.copy(extractionMode = it) } }

            Spacer(Modifier.height(8.dp))
            Section("Prettify")
            // Prettify on Add's bar is always there where AI is; this tidies every task as it is saved
            SettingSwitch(
                "Prettify as tasks are saved",
                "AI tidies each task written on Add once it is saved: “devo ritirare il pane domani alle 7” becomes “Ritira il pane”, tomorrow at 7. What you wrote stays on its page; Undo on the toast puts it back.",
                settings.prettifyOnSave, icon = AppIcons.Sparkle,
            ) { change { s -> s.copy(prettifyOnSave = it) } }
            // only for the tasks tidied as they are saved: Prettify on Add shows the AI's reading first, the rules' a tap away
            if (settings.prettifyOnSave) OptionsCard(
                "When AI and rules disagree",
                "The reading a task gets as it is saved. With Rules it stays as you wrote it.",
                listOf(false to "Rules", true to "AI"), settings.prettifyAiWins,
            ) { change { s -> s.copy(prettifyAiWins = it) } }

            Spacer(Modifier.height(8.dp))
            Section("AI")
            // each step of AI processing runs on this phone unless its switch sends it to the cloud
            AiStep.entries.forEach { step ->
                SettingSwitch(step.cloudSwitchTitle(), step.cloudSwitchDescription(), step in settings.cloudAiSteps, icon = AppIcons.Cloud) { on ->
                    change { s -> s.copy(cloudAiSteps = if (on) s.cloudAiSteps + step else s.cloudAiSteps - step) }
                }
            }
            ActionRow(
                AppIcons.Lock, "Google AI Studio key",
                state.aiKey?.let { "$CLOUD_MODEL_NAME · key …${it.ending}" } ?: "Not set. Your own key, for the steps in the cloud",
            ) { editingAiKey = true }
            OptionsCard("Local model", "Only the selected model is loaded. Note text stays on this device.",
                LocalModel.entries.map { it to it.displayName() }, settings.localModel,
            ) { change { s -> s.copy(localModel = it) } }
            LocalModelsCard(state.models,
                onDownload = { viewModel.onAction(ProfileAction.DownloadModel(it)) },
                onCancel = { viewModel.onAction(ProfileAction.CancelModel(it)) },
                onRemove = { viewModel.onAction(ProfileAction.RemoveModel(it)) },
            )

            Spacer(Modifier.height(8.dp))
            Section("Pallino Cloud")
            val cloud = state.cloud
            SettingSwitch(
                "Pallino Cloud",
                when (cloud) {
                    CloudAccount.SignedOut -> "Sign in to keep your profile and spaces in your account"
                    is CloudAccount.SignedIn -> "${cloud.profile.email} · profile and spaces in step"
                    is CloudAccount.Expired -> "${cloud.email} · the session has ended"
                },
                cloud != CloudAccount.SignedOut,
                icon = AppIcons.Cloud,
            ) { on -> if (on) signingIn = true else viewModel.onAction(ProfileAction.CloudTurnedOff) }
            if (cloud is CloudAccount.Expired) ActionRow(AppIcons.Cloud, "Sign in again", "To keep the profile and spaces in step") { signingIn = true }
            if (state.refused.isNotEmpty()) {
                val names = state.refused.joinToString(", ") { "“${it.name.take(40)}”" + if (it.reason == "name") " (name)" else "" }
                Text(
                    "Not in your account: $names. Pallino Cloud takes a name of 1 to 100 characters on one line; " +
                        "renamed, it goes.",
                    color = Ink.Muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
            if (cloud is CloudAccount.SignedIn && state.sharingAvailable) {
                ActionRow(AppIcons.Users, "Join a shared space", "With the link or the QR code of an invitation") { onJoinSpace() }
            }
            if (cloud is CloudAccount.SignedIn && state.keysAvailable) {
                ActionRow(AppIcons.Key, "API keys", "For programs that act for you, such as an MCP server") { onOpenKeys() }
            }
            if (cloud is CloudAccount.SignedIn && state.picturesAvailable) {
                SettingSwitch("Pictures in advance", "On Wi-Fi, the pictures of notes come before a note shows them", state.picturesInAdvance, icon = AppIcons.Picture) { on ->
                    viewModel.onAction(ProfileAction.PicturesInAdvance(on))
                }
            }
            if (cloud is CloudAccount.SignedIn) {
                ActionRow(AppIcons.Trash, "Delete Pallino Cloud account", "The account and what it keeps; this phone keeps everything", danger = true) {
                    deletingCloudAccount = true
                }
            }

            Spacer(Modifier.height(8.dp))
            Section("Data")
            ActionRow(AppIcons.Export, "Export all notes", "A .zip with one file per note: Markdown for other apps, or Pallino to keep everything") {
                exportNotes = true
            }
            ActionRow(AppIcons.Export, "Export backup", "One .json file with every task, note and preference") {
                scope.launch {
                    val file = viewModel.backupFile()
                    // with pictures, a zip of the backup and its img/ folder
                    if (file.zip) exporter.saveZip("pallino-backup-${LocalDate.now()}.zip", file.bytes)
                    else exporter.saveJson("pallino-backup-${LocalDate.now()}.json", file.bytes.toString(Charsets.UTF_8))
                }
            }
            ActionRow(AppIcons.Import, "Import", "A Pallino backup (.json) is added to what's here; notes (.md, .pallino or a .zip of them) to ${state.spaces.firstOrNull { it.id == settings.currentSpace }?.name.orEmpty()}") {
                exporter.openFile { name, bytes -> viewModel.onAction(ProfileAction.FileImported(name, bytes)) }
            }
            SettingSwitch(
                "Automatic backup",
                "Once a day, as Pallino opens: a full backup on this phone, the last 7 kept. Export backup for a copy elsewhere.",
                settings.autoBackup,
            ) { change { s -> s.copy(autoBackup = it) } }
            ActionRow(AppIcons.History, "Automatic backups", "Restore one from the last 7 days") { showAutoBackups = true }
            ActionRow(
                AppIcons.Trash, "Trash",
                if (state.trash.isEmpty()) "Empty. What you delete stays 30 days, to put it back"
                else "${state.trash.size} deleted " + (if (state.trash.size == 1) "thing" else "things") + ", each kept 30 days",
            ) { showTrash = true }
            ActionRow(AppIcons.Trash, "Erase all data", "Deletes everything on this phone: tasks, notes, spaces, projects, places and preferences", danger = true) {
                confirmErase = true
            }

            Spacer(Modifier.height(8.dp))
            // the test tube marks the whole section as experiments, not each card
            Section("Labs", icon = AppIcons.TestTube)
            SettingSwitch(
                "Space schedule (experimental)",
                "Open a space by weekday and time. Task notifications always take precedence.",
                settings.spaceOpening.enabled,
            ) { change { s -> s.copy(spaceOpening = s.spaceOpening.copy(enabled = it)) } }
            ActionRow(AppIcons.Clock, "Configure space schedules", "${settings.spaceOpening.rules.size} schedules · optional local habit learning") { showSpaceSchedules = true }
            SettingSwitch(
                "Space dots (experimental)",
                "The dots of Add on Tasks, Notes, Focus and Timeline too, at the right edge: a tap or a slide shows another space on every tab. All spaces is in the menu.",
                settings.spaceDots,
            ) { change { s -> s.copy(spaceDots = it) } }
            Text(
                "Pallino $version\nEverything is saved on this phone. With Pallino Cloud on, your profile is kept in your account too.",
                color = Ink.Faint, fontSize = 12.sp, lineHeight = 17.sp, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
            )
        }
    }

    if (editingAiKey) AiKeyDialog(
        saved = state.aiKey, onSave = viewModel::saveAiKey,
        onRemove = { viewModel.onAction(ProfileAction.AiKeyRemoved) }, onDone = { editingAiKey = false },
    )

    if (signingIn) {
        val cloud = state.cloud
        CloudSignInDialog(
            server = (cloud as? CloudAccount.Expired)?.server ?: state.defaultServer,
            email = (cloud as? CloudAccount.Expired)?.email.orEmpty(),
            firstName = state.settings.firstName, lastName = state.settings.lastName,
            onSignIn = viewModel::signIn, onRegister = viewModel::register,
            onDone = { signingIn = false },
        )
    }

    if (deletingCloudAccount) {
        DeleteCloudAccountDialog(
            email = (state.cloud as? CloudAccount.SignedIn)?.profile?.email.orEmpty(),
            onDelete = viewModel::deleteCloudAccount, onDone = { deletingCloudAccount = false },
        )
    }

    if (showSpaceSchedules) SpaceSchedulesSheet(
        settings.spaceOpening, state.spaces, settings.currentSpace ?: state.spaces.first().id, toaster,
        onChange = { opening -> change { s -> s.copy(spaceOpening = opening) } }, onDismiss = { showSpaceSchedules = false },
    )

    if (showNavigation) NavigationSettingsSheet(
        preferences = settings.navigation, onChange = { n -> change { s -> s.copy(navigation = n) } }, onDismiss = { showNavigation = false },
    )

    if (exportNotes) {
        fun export(format: NoteFormat) {
            exportNotes = false
            scope.launch { exporter.saveZip("pallino-notes-${format.ext}.zip", viewModel.notesZip(format)) }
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
            text = { Text("Every task, note, space, project, place and preference on this phone is deleted, and the trash is emptied. The automatic backups stay, to restore one if you change your mind. You're signed out of Pallino Cloud too; the account and its spaces stay there.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmErase = false
                    viewModel.onAction(ProfileAction.EraseAll)
                    ProfilePhoto.remove(context)
                }) { Text("Erase", color = Ink.Danger) }
            },
            dismissButton = { TextButton(onClick = { confirmErase = false }) { Text("Cancel") } },
        )
    }

    if (showTrash) TrashDialog(
        state.trash, onRestore = { viewModel.onAction(ProfileAction.TrashRestored(it)) }, onEmpty = { viewModel.onAction(ProfileAction.TrashEmptied) },
    ) { showTrash = false }
    if (showAutoBackups) {
        AutoBackupsDialog(onRestore = {
            showAutoBackups = false
            viewModel.onAction(ProfileAction.AutoBackupPicked(it))
        }) { showAutoBackups = false }
    }

    state.pendingBackup?.let { pending ->
        val b = pending.contents
        val restoring = pending.restoring
        AlertDialog(
            onDismissRequest = { viewModel.onAction(ProfileAction.BackupDismissed) },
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
                TextButton(onClick = { viewModel.onAction(ProfileAction.BackupConfirmed) }) { Text(if (restoring) "Restore" else "Import") }
            },
            dismissButton = { TextButton(onClick = { viewModel.onAction(ProfileAction.BackupDismissed) }) { Text("Cancel") } },
        )
    }
}

/**
 * Places the user goes often. "at Main library" in a task is then recognised as a whole, and the task editor
 * offers them as choices.
 */
@Composable
private fun KnownLocations(places: List<Place>, onAction: (ProfileAction) -> Unit) {
    var newPlace by remember { mutableStateOf("") }
    var renaming by remember { mutableStateOf<Place?>(null) }
    fun add() {
        val n = newPlace.trim()
        if (n.isEmpty()) return
        onAction(ProfileAction.PlaceAdded(n))
        newPlace = ""
    }
    Text(
        "Write “at ${places.firstOrNull()?.name ?: "Main library"}” in a task and Pallino knows the place, even with more than one word.",
        color = Ink.Muted, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(horizontal = 4.dp),
    )
    places.forEach { p ->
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
            RoundIconButton(AppIcons.Trash, "Remove ${p.name}", { onAction(ProfileAction.PlaceDeleted(p.id)) }, background = Color.Transparent, tint = Ink.Muted)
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
                    onAction(ProfileAction.PlaceRenamed(p.id, text))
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
private fun <T> OptionsCard(
    title: String, sub: String, options: List<Pair<T, String>>, current: T, wrap: Boolean = false,
    /** The typeface of an option's name: a font is shown in itself. */
    fontOf: (T) -> FontFamily? = { null },
    onPick: (T) -> Unit,
) {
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
                        Text(label, color = if (on) Ink.OnAccent else Ink.Text, fontSize = 14.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, fontFamily = fontOf(value), maxLines = 1)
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
                    Text(label, color = if (on) Ink.OnAccent else Ink.Text, fontSize = 14.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, fontFamily = fontOf(value), maxLines = 1)
                }
            }
        }
    }
}

/** A summary: a switch, and when it's on, its time, picked on the clock ([default] when switched on). */
@Composable
private fun SummaryCard(title: String, sub: String, at: LocalTime?, default: LocalTime, onChange: (LocalTime?) -> Unit) {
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
        TimeDialog(at, onSet = { onChange(it); picking = false }, onDismiss = { picking = false })
    }
}

/** The times "tomorrow morning", "this afternoon", "domani sera" give a task with no time written, each changed on the clock. */
@Composable
internal fun DayPartsCard(parts: DayParts, onChange: (DayParts) -> Unit) {
    var picking by remember { mutableStateOf<DayPart?>(null) }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Ink.Chip)
            .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column {
            Text("Morning, afternoon, evening", color = Ink.Text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Text("The time of a task for “tomorrow morning” or “domani sera”, when you don't write one.", color = Ink.Muted, fontSize = 13.sp, lineHeight = 18.sp)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DayPart.entries.forEach { part ->
                val name = dayPartName(part)
                val at = timeLabel(parts.at(part))
                Column(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Ink.Surface)
                        .clickable(role = Role.Button) { picking = part }
                        .semantics { contentDescription = "$name at $at. Change the time" }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    Text(name, color = Ink.Muted, fontSize = 13.sp, maxLines = 1)
                    Text(at, color = Ink.Text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
    picking?.let { part ->
        TimeDialog(parts.at(part), onSet = { onChange(parts.with(part, it)); picking = null }, onDismiss = { picking = null })
    }
}

private fun dayPartName(part: DayPart) = when (part) {
    DayPart.Morning -> "Morning"
    DayPart.Afternoon -> "Afternoon"
    DayPart.Evening -> "Evening"
}

/** A time picked on the clock, 24-hour if the phone is. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(at: LocalTime, onSet: (LocalTime) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val state = rememberTimePickerState(initialHour = at.hour, initialMinute = at.minute, is24Hour = DateFormat.is24HourFormat(context))
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = { onSet(LocalTime.of(state.hour, state.minute)) }) { Text("Set") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        text = { TimePicker(state = state) },
    )
}

/** "8:30", "20:05". */
private fun timeLabel(t: LocalTime) = "%d:%02d".format(t.hour, t.minute)

@Composable
private fun SettingSwitch(
    title: String, sub: String, on: Boolean, icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    enabled: Boolean = true, onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Ink.Chip)
            .toggleable(value = on, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .padding(start = 14.dp, end = 10.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        icon?.let { Icon(it, null, tint = Ink.Text, modifier = Modifier.size(20.dp)) }
        Column(Modifier.weight(1f)) {
            Text(title, color = Ink.Text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Text(sub, color = Ink.Muted, fontSize = 13.sp, lineHeight = 18.sp)
        }
        Switch(
            checked = on,
            onCheckedChange = null,
            enabled = enabled,
            colors = SwitchDefaults.colors(checkedTrackColor = Ink.Accent, checkedThumbColor = Ink.OnAccent),
        )
    }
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
private fun Section(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector? = null) {
    Row(
        Modifier.padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(text, color = Ink.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        icon?.let { Icon(it, null, tint = Ink.Text, modifier = Modifier.size(16.dp)) }
    }
}
