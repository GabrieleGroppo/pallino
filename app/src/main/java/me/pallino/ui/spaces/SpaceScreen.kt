package me.pallino.ui.spaces

import androidx.compose.ui.draw.alpha
import me.pallino.logic.projects.ProjectIconKeys
import me.pallino.ui.pool.PageTop
import me.pallino.ui.pool.SpaceMark
import me.pallino.ui.projects.ProjectIconGrid
import me.pallino.ui.projects.ProjectIcons
import me.pallino.ui.common.rememberCollapsingHeaderState
import me.pallino.ui.common.collapsible
import androidx.compose.ui.input.nestedscroll.nestedScroll
import me.pallino.ui.theme.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.pallino.data.Person
import me.pallino.data.Project
import me.pallino.data.Space
import me.pallino.data.SpaceId
import me.pallino.data.sharing.Invitation
import me.pallino.data.sharing.SpaceMember
import me.pallino.data.sharing.SpaceRole
import me.pallino.ui.sharing.InviteDialog
import me.pallino.data.qualifiedProjectName
import me.pallino.ui.*
import me.pallino.ui.common.EntryScope
import me.pallino.ui.common.HoldPageGestures
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.launch
import me.pallino.logic.spaceGuide
import me.pallino.ui.pool.notesAndTags

/** The index that opens [SpaceScreen] on a new space, not created until its Create button. */

/** The longest space name the field takes. Only what is typed: a longer one from a backup or Pallino Cloud stays as it is. */
private const val SpaceNameMax = 40

/**
 * One space's settings: name, colour, the prompt that tells the AI what matters here, its projects and its people.
 * Everything is saved as it is changed; the name when you finish editing it, and only if no other space has it.
 */
@Composable
fun SpaceRoute(factory: ViewModelProvider.Factory, spaceId: SpaceId, onBack: () -> Unit, onCreated: (SpaceId) -> Unit = {}) =
    EntryScope("space:${spaceId.value}") {
        val viewModel: SpaceViewModel = viewModel(factory = factory)
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        if (!state.isLoading) SpaceScreen(state, viewModel, onBack, onCreated)
    }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SpaceScreen(state: SpaceUiState, viewModel: SpaceViewModel, onBack: () -> Unit, onCreated: (SpaceId) -> Unit = {}) {
    val index = state.space?.id ?: NEW_SPACE
    // a new space is a draft until Create: leaving the page without it makes nothing
    val isNew = state.isNew
    HoldPageGestures(isNew)
    val space = state.space
    val scope = rememberCoroutineScope()
    fun act(action: SpaceAction) = viewModel.onAction(action)
    if (space == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val focus = LocalFocusManager.current
    var name by remember(index) { mutableStateOf(space.name) }
    var prompt by remember(index) { mutableStateOf(space.prompt) }
    // Whether the name in the field is what the user typed: only that is saved, and only that a change from elsewhere
    // doesn't replace. Otherwise a page just opened and left would send its old name back over a newer one.
    var nameEdited by remember(index) { mutableStateOf(false) }
    var promptFocused by remember(index) { mutableStateOf(false) }
    LaunchedEffect(space.name) { if (!nameEdited) name = space.name }
    // the prompt is saved as it is typed: while typing, what comes back is what was just written
    LaunchedEffect(space.prompt, promptFocused) { if (!promptFocused) prompt = space.prompt }
    var newProject by remember(index) { mutableStateOf("") }
    var newPerson by remember(index) { mutableStateOf("") }
    // the person being changed (name and role), while their dialog is open
    var editingPerson by remember { mutableStateOf<Person?>(null) }
    var renaming by remember { mutableStateOf<Project?>(null) }
    var removing by remember { mutableStateOf<Project?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    var deleted by remember { mutableStateOf(false) }
    // shared spaces: the invitation just made, leaving, and who is being taken out
    var invitation by remember { mutableStateOf<Invitation?>(null) }
    var inviting by remember { mutableStateOf(false) }
    var confirmLeave by remember { mutableStateOf(false) }
    var removingMember by remember { mutableStateOf<SpaceMember?>(null) }
    // another account's space: its name, colour and prompt are the owner's
    val canEdit = !state.isMember
    val projects = state.projects
    val tasks = state.openTasks
    val notes = state.notes
    val nameTaken = state.nameTaken(name)

    // The name is saved when editing ends (Done, leaving the field or the page), not letter by letter: on the way
    // to "Personal" the space would otherwise be left called "Persona". A name in use goes back to the saved one.
    fun saveName() {
        if (isNew || deleted || !nameEdited) return
        val typed = name
        scope.launch {
            name = viewModel.rename(typed)
            nameEdited = false
        }
    }
    // leaving the page: saved all the same (the ViewModel finishes it after the page has gone)
    val latestName by rememberUpdatedState(name)
    val latestEdited by rememberUpdatedState(nameEdited)
    DisposableEffect(index) { onDispose { if (!isNew && !deleted && latestEdited) viewModel.onAction(SpaceAction.Renamed(latestName)) } }

    fun create() {
        scope.launch { viewModel.create(name)?.let(onCreated) }
    }

    fun addPerson() {
        val n = newPerson.trim()
        if (n.isEmpty()) return
        // a name already here stays in the field, and a message says so
        scope.launch { if (viewModel.addPerson(n)) newPerson = "" }
    }

    // names are unique in a space ("Charity dinner" and "charity-dinner" are the same project)
    val projectTaken = state.projectTaken(newProject)
    fun addProject() {
        val n = newProject.trim()
        if (n.isEmpty()) return
        if (!projectTaken) newProject = ""
        act(SpaceAction.ProjectAdded(n))
    }

    val h = space.header
    val collapsing = rememberCollapsingHeaderState()
    Column(Modifier.fillMaxSize().background(Ink.Surface).nestedScroll(collapsing.connection)) {
        PageTop(
            onBack, Modifier.statusBarsPadding(), space, back = if (isNew) "Back, without creating the space" else "Back",
            end = {
                if (isNew) Pill(onClick = { create() }, background = h.strong, height = 44.dp, startPad = 16.dp, endPad = 18.dp) {
                    Icon(AppIcons.Check, null, tint = h.onStrong, modifier = Modifier.size(18.dp))
                    Text("Create", color = h.onStrong, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            },
        ) {
            BasicTextField(
                value = name,
                readOnly = !canEdit,
                onValueChange = {
                    if (it.length <= SpaceNameMax || it.length < name.length) {
                        name = it
                        nameEdited = true
                    }
                },
                singleLine = true,
                textStyle = TextStyle(color = Ink.Text, fontSize = 26.sp, fontWeight = FontWeight.Bold),
                cursorBrush = SolidColor(Ink.Text),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { if (!it.isFocused) saveName() }
                    .semantics { contentDescription = "Space name" },
                decorationBox = { inner ->
                    Box {
                        if (name.isEmpty()) Text("Space name", color = Ink.Faint, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                        inner()
                    }
                },
            )
        }
        Column(Modifier.padding(horizontal = 24.dp)) {
            // what the space has goes up as the page scrolls; its name stays
            Column(Modifier.collapsible(collapsing)) {
                if (nameTaken) {
                    Text(
                        "“${name.trim()}” is already a space: pick another name",
                        color = Ink.Danger, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                } else if (isNew) {
                    Text("A new space: name it, pick its colour, then Create.", color = Ink.Muted, fontSize = 14.sp)
                } else {
                    Text(
                        "$tasks open tasks" + (if (notesAndTags) " · $notes " + (if (notes == 1) "note" else "notes") else "") + " · ${projects.size} " + (if (projects.size == 1) "project" else "projects"),
                        color = Ink.Muted, fontSize = 14.sp,
                    )
                }
            }
        }

        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                // outside the scroll: what can be seen ends at the keyboard, and the field being typed in comes into it
                .imePadding()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (state.isMember) {
                Text(
                    "Shared with you by ${state.sharing?.members?.firstOrNull { it.role == SpaceRole.Owner }?.name ?: state.sharing?.owner ?: "its owner"}: " +
                        "only they can change its name, colour and prompt. Projects, tasks and notes are everyone's.",
                    color = Ink.Muted, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
            SectionTitle("Colour and shape")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Palettes.forEachIndexed { i, p ->
                    val on = space.palette == i
                    val other = state.paletteUsedBy(i)
                    Box(
                        Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable(enabled = canEdit, role = Role.RadioButton) { act(SpaceAction.PaletteChanged(i)) }
                            .semantics {
                                contentDescription = "Colour ${i + 1}" + if (on) ", selected" else if (other != null) ", ${other.name} has it" else ""
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        // each colour with its shape: how the space is told on every page
                        SpaceMark(space.copy(palette = i), 36.dp, Modifier.alpha(if (on || other == null) 1f else 0.25f))
                        if (on) Icon(AppIcons.CheckBold, null, tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }
            }
            // two that were the same already, or came so with an account or a backup
            state.paletteUsedBy(space.palette)?.takeIf { canEdit }?.let {
                Text("${it.name} has the same: choose another to tell them apart.", color = Ink.Muted, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(horizontal = 4.dp))
            }

            Spacer(Modifier.height(8.dp))
            SectionTitle("Prompt")
            Text(
                "Tell Pallino what matters in ${(if (isNew) name else space.name).trim().ifEmpty { "this space" }}: what comes first and what can wait. Focus ranks this space's tasks with it.",
                color = Ink.Muted, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(horizontal = 4.dp),
            )
            OutlinedTextField(
                value = prompt,
                onValueChange = {
                    prompt = it
                    act(SpaceAction.PromptChanged(it))
                },
                placeholder = { Text("e.g. The thesis comes first. Reading groups can wait.") },
                readOnly = !canEdit,
                minLines = 3,
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = space.main, cursorColor = space.main),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth().onFocusChanged { promptFocused = it.isFocused },
            )
            // what the (rule-based, for now) AI understood
            val guide = spaceGuide(prompt)
            if (guide.isEmpty) {
                Text(
                    if (prompt.isBlank()) "No prompt: Focus uses only dates, priority and who it's for." else "Nothing to go on yet: name the things that matter, like a project or a #tag.",
                    color = Ink.Faint, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(horizontal = 4.dp),
                )
            } else {
                Text("Pallino picked up", color = Ink.Text, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp, top = 4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    guide.focus.values.forEach { WordChip(it, "first", filled = true, color = space.main) }
                    guide.later.values.forEach { WordChip(it, "can wait", filled = false, color = space.ink) }
                }
                val top = state.top
                if (top.isNotEmpty()) {
                    Text("Top of Focus in ${space.name} now", color = Ink.Text, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp, top = 8.dp))
                    top.forEachIndexed { i, r ->
                        Row(
                            Modifier.fillMaxWidth().background(space.rowBg, RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text("${i + 1}", color = space.main, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Column(Modifier.weight(1f)) {
                                Text(r.task.title, color = Ink.Text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                r.reasons.firstOrNull { "prompt" in it }?.let { Text(it, color = Ink.Muted, fontSize = 12.sp) }
                            }
                        }
                    }
                }
            }
            Text(
                "Focus reads the prompt on the phone, by matching words; Tidy gives it to the AI as written.",
                color = Ink.Faint, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(horizontal = 4.dp),
            )

            if (isNew) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "Projects and people can be added once the space is created.",
                    color = Ink.Muted, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 4.dp),
                )
                return@Column
            }

            Spacer(Modifier.height(8.dp))
            SectionTitle("Projects")
            if (projects.isEmpty()) {
                Text((if (notesAndTags) "Group tasks and notes of this space." else "Group the tasks of this space: # calls one up.") + " A project has no subprojects.", color = Ink.Muted, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 4.dp))
            }
            projects.forEach { row ->
                val p = row.project
                val pt = row.openTasks
                val pn = row.notes
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Ink.Chip)
                        .clickable(onClickLabel = "Change project") { renaming = p }
                        .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(Modifier.size(36.dp).background(space.main.copy(alpha = 0.14f), CircleShape), contentAlignment = Alignment.Center) {
                        Icon(ProjectIcons.of(p), null, tint = space.main, modifier = Modifier.size(20.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(p.name, color = Ink.Text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                        Text("$pt open tasks" + if (notesAndTags) " · $pn " + (if (pn == 1) "note" else "notes") else "", color = Ink.Muted, fontSize = 13.sp)
                    }
                    RoundIconButton(AppIcons.Trash, "Delete project ${p.name}", { removing = p }, background = Color.Transparent, tint = Ink.Muted)
                }
            }
            if (state.canAddProject) {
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
                        value = newProject,
                        onValueChange = { newProject = it },
                        singleLine = true,
                        textStyle = TextStyle(color = Ink.Text, fontSize = 16.sp),
                        cursorBrush = SolidColor(space.main),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { addProject() }),
                        modifier = Modifier.weight(1f).padding(vertical = 16.dp).semantics { contentDescription = "New project" },
                        decorationBox = { inner ->
                            Box {
                                if (newProject.isEmpty()) Text("New project", color = Ink.Faint, fontSize = 16.sp)
                                inner()
                            }
                        },
                    )
                    if (newProject.isNotBlank() && !projectTaken) RoundIconButton(AppIcons.Plus, "Add project", { addProject() }, size = 40.dp, iconSize = 18.dp, background = space.main)
                }
                if (projectTaken) {
                    Text(
                        "“${newProject.trim()}” is already a project here",
                        color = Ink.Danger, fontSize = 14.sp,
                        modifier = Modifier.padding(horizontal = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
            } else {
                Text(PROJECTS_FULL, color = Ink.Muted, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 4.dp))
            }

            // the people tasks here can be assigned to (also with @name when writing a task)
            Spacer(Modifier.height(8.dp))
            SectionTitle("People")
            if (space.people.isEmpty()) {
                Text("Who tasks here can be for, and their role here.", color = Ink.Muted, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 4.dp))
            }
            space.people.forEach { p ->
                val person = p.name
                val open = state.openByPerson[person] ?: 0
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Ink.Chip)
                        .clickable(onClickLabel = "Change $person") { editingPerson = p }
                        .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(AppIcons.Person, null, tint = space.main, modifier = Modifier.size(20.dp))
                    Column(Modifier.weight(1f)) {
                        Text(person, color = Ink.Text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                        // their role in this space, then their open tasks
                        Text(
                            listOfNotNull(p.role.ifBlank { null }, "$open open " + (if (open == 1) "task" else "tasks")).joinToString(" · "),
                            color = Ink.Muted, fontSize = 13.sp,
                        )
                    }
                    RoundIconButton(AppIcons.Trash, "Remove $person", {
                        act(SpaceAction.PersonRemoved(person))
                    }, background = Color.Transparent, tint = Ink.Muted)
                }
            }
            if (state.canAddPerson) {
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
                        value = newPerson,
                        onValueChange = { newPerson = it },
                        singleLine = true,
                        textStyle = TextStyle(color = Ink.Text, fontSize = 16.sp),
                        cursorBrush = SolidColor(space.main),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { addPerson() }),
                        modifier = Modifier.weight(1f).padding(vertical = 16.dp).semantics { contentDescription = "New person" },
                        decorationBox = { inner ->
                            Box {
                                if (newPerson.isEmpty()) Text("New person", color = Ink.Faint, fontSize = 16.sp)
                                inner()
                            }
                        },
                    )
                    if (newPerson.isNotBlank()) RoundIconButton(AppIcons.Plus, "Add person", { addPerson() }, size = 40.dp, iconSize = 18.dp, background = space.main)
                }
            } else {
                Text(PEOPLE_FULL, color = Ink.Muted, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 4.dp))
            }

            if (state.sharingAvailable) {
                Spacer(Modifier.height(8.dp))
                SectionTitle("Shared")
                val sharing = state.sharing
                if (sharing == null) {
                    Text(
                        "It goes to your Pallino Cloud account at the next sync; then you can invite someone into it.",
                        color = Ink.Muted, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 4.dp),
                    )
                } else {
                    if (!sharing.isShared) {
                        Text(
                            "Only you. Invite someone with a Pallino Cloud account on your server: they see and change what is here.",
                            color = Ink.Muted, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                    if (sharing.isShared) sharing.members.forEach { m ->
                        val you = m.id == sharing.membershipId
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(Ink.Chip)
                                .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
                                .heightIn(min = 48.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(AppIcons.Person, null, tint = space.main, modifier = Modifier.size(20.dp))
                            Column(Modifier.weight(1f)) {
                                Text(m.name + if (you) " (you)" else "", color = Ink.Text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                                Text(if (m.role == SpaceRole.Owner) "Owner" else "Member", color = Ink.Muted, fontSize = 13.sp)
                            }
                            if (sharing.isOwner && !you) {
                                RoundIconButton(AppIcons.Close, "Remove ${m.name} from ${space.name}", { removingMember = m },
                                    background = Color.Transparent, tint = Ink.Muted)
                            }
                        }
                    }
                    if (sharing.isOwner) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(Ink.Chip)
                                .clickable(enabled = !inviting, role = Role.Button) {
                                    inviting = true
                                    scope.launch { invitation = viewModel.invite(); inviting = false }
                                }
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(AppIcons.Users, null, tint = space.main, modifier = Modifier.size(20.dp))
                            Column(Modifier.weight(1f)) {
                                Text("Invite someone", color = Ink.Text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                                Text("A QR code and a link, for one person, for seven days", color = Ink.Muted, fontSize = 13.sp)
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            if (state.isMember) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Ink.Chip)
                        .clickable(role = Role.Button) { confirmLeave = true }
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(AppIcons.Back, null, tint = Ink.Danger, modifier = Modifier.size(20.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Leave space", color = Ink.Danger, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                        Text("It stays for the others; it goes from your phone", color = Ink.Muted, fontSize = 13.sp)
                    }
                }
                return@Column
            }
            val canDelete = state.spaces.size > 1
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Ink.Chip)
                    .clickable(enabled = canDelete, role = Role.Button) { confirmDelete = true }
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val col = if (canDelete) Ink.Danger else Ink.Faint
                Icon(AppIcons.Trash, null, tint = col, modifier = Modifier.size(20.dp))
                Column(Modifier.weight(1f)) {
                    Text("Delete space", color = col, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                    Text(
                        when {
                            !canDelete -> "You need at least one space"
                            state.isEmpty -> "It's empty: its projects go with it"
                            else -> "Move what's in it to another space, or delete it all"
                        },
                        color = Ink.Muted, fontSize = 13.sp,
                    )
                }
            }
        }
    }

    renaming?.let { p ->
        var text by remember(p.id) { mutableStateOf(p.name) }
        var icon by remember(p.id) { mutableStateOf(p.icon) }
        val taken = state.projectTaken(text, except = p.id)
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("Project") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = text, onValueChange = { text = it }, singleLine = true, isError = taken, label = { Text("Name") },
                        supportingText = if (taken) ({ Text("“${text.trim()}” is already a project here") }) else null,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text("Icon", color = Ink.Muted, fontSize = 14.sp)
                    ProjectIconGrid(icon, space.main, { icon = it }, suggested = ProjectIconKeys.suggest(text))
                }
            },
            confirmButton = {
                TextButton(enabled = text.isNotBlank() && !taken, onClick = {
                    if (text.trim() != p.name) act(SpaceAction.ProjectRenamed(p.id, text))
                    if (icon != p.icon) act(SpaceAction.ProjectIconChanged(p.id, icon))
                    renaming = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("Cancel") } },
        )
    }
    editingPerson?.let { p ->
        var name by remember(p) { mutableStateOf(p.name) }
        var role by remember(p) { mutableStateOf(p.role) }
        AlertDialog(
            onDismissRequest = { editingPerson = null },
            title = { Text(p.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words), modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = role, onValueChange = { role = it }, label = { Text("Role in ${space.name}") },
                        placeholder = { Text("e.g. Prefetto") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch { if (viewModel.editPerson(p.name, name, role)) editingPerson = null }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editingPerson = null }) { Text("Cancel") } },
        )
    }
    removing?.let { p ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text("Delete “${qualifiedProjectName(space.name, p.name)}”?") },
            text = { Text("Its tasks and notes stay in ${space.name}, without a project.") },
            confirmButton = {
                TextButton(onClick = {
                    removing = null
                    act(SpaceAction.ProjectDeleted(p.id))
                }) { Text("Delete", color = Ink.Danger) }
            },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Cancel") } },
        )
    }
    invitation?.let { InviteDialog(space.name, it) { invitation = null } }
    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text("Leave ${space.name}?") },
            text = {
                Text(
                    "It stays as it is for the others. It goes from this phone with its projects; tasks and notes only on " +
                        "this phone go to the trash. To come back, the owner invites you again.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmLeave = false
                    scope.launch { if (viewModel.leave()) onBack() }
                }) { Text("Leave", color = Ink.Danger) }
            },
            dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text("Cancel") } },
        )
    }
    removingMember?.let { m ->
        AlertDialog(
            onDismissRequest = { removingMember = null },
            title = { Text("Remove ${m.name}?") },
            text = { Text("${space.name} goes from their phones. What they wrote here stays.") },
            confirmButton = {
                TextButton(onClick = {
                    removingMember = null
                    viewModel.removeMember(m)
                }) { Text("Remove", color = Ink.Danger) }
            },
            dismissButton = { TextButton(onClick = { removingMember = null }) { Text("Cancel") } },
        )
    }
    if (confirmDelete) {
        val empty = state.isEmpty
        val others = state.spaces.filter { it.id != index }
        // where its tasks, notes and projects go; null deletes them with the space
        var moveTo by remember(index) { mutableStateOf<SpaceId?>(others.firstOrNull()?.id) }
        fun delete(target: SpaceId?) {
            confirmDelete = false
            deleted = true
            scope.launch { if (viewModel.delete(target)) onBack() else deleted = false }
        }
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${space.name}?") },
            text = {
                if (empty) {
                    Text(
                        if (projects.isEmpty()) "The space is removed."
                        else "The space and its projects are removed: " + projects.joinToString { qualifiedProjectName(space.name, it.project.name) } + ".",
                    )
                } else {
                    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("It has $tasks open " + (if (tasks == 1) "task" else "tasks") + ", $notes " + (if (notes == 1) "note" else "notes") + " and ${projects.size} " + (if (projects.size == 1) "project" else "projects") + ". Move them to:")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            others.forEach { s ->
                                val i = s.id
                                val on = moveTo == i
                                Row(
                                    Modifier
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(if (on) s.main else s.container)
                                        .clickable(role = Role.RadioButton) { moveTo = i }
                                        .padding(horizontal = 14.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Box(Modifier.size(8.dp).background(if (on) Color.White else s.main, CircleShape))
                                    Text(s.name, color = if (on) Color.White else s.ink, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                }
                            }
                        }
                        others.firstOrNull { it.id == moveTo }?.let { target -> ProjectMoveLines(state.movesTo(target.id), space.name, target.name) }
                        Text(
                            "Delete everything instead",
                            color = Ink.Danger, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button) { delete(null) }.padding(vertical = 8.dp),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { delete(if (empty) null else moveTo) }) {
                    Text(if (empty) "Delete" else "Move and delete", color = Ink.Danger)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, color = Ink.Text, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp))
}

@Composable
private fun WordChip(word: String, label: String, filled: Boolean, color: Color) {
    Row(
        Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (filled) color else Color.Transparent)
            .border(1.dp, color, RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(word, color = if (filled) Color.White else color, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Text(label, color = if (filled) Color.White.copy(alpha = 0.85f) else color.copy(alpha = 0.8f), fontSize = 12.sp)
    }
}
