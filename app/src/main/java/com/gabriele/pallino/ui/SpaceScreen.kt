package com.gabriele.pallino.ui

import com.gabriele.pallino.ui.theme.*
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
import com.gabriele.pallino.data.AppStore
import com.gabriele.pallino.data.Person
import com.gabriele.pallino.data.Project
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.Spaces
import com.gabriele.pallino.data.spaceFor
import com.gabriele.pallino.data.spaceOf
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.logic.rankAll
import com.gabriele.pallino.logic.spaceGuide

/** The index that opens [SpaceScreen] on a new space, not created until its Create button. */
val NEW_SPACE = SpaceId("new")

/**
 * One space's settings: name, colour, the prompt that tells the AI what matters here, its projects and its people.
 * Everything is saved as it is changed; the name when you finish editing it, and only if no other space has it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SpaceScreen(store: AppStore, spaceId: SpaceId, toaster: Toaster, onBack: () -> Unit, onCreated: (SpaceId) -> Unit = {}) {
    val index = spaceId
    // a new space is a draft until Create: leaving the page without it makes nothing
    val isNew = index == NEW_SPACE
    var draft by remember(index) {
        // the first colour no space uses yet
        val used = Spaces.map { it.palette }.toSet()
        mutableStateOf(Space("", Palettes.indices.firstOrNull { it !in used } ?: (Spaces.size % Palettes.size), id = NEW_SPACE))
    }
    val space = if (isNew) draft else spaceOf(index)
    if (space == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val focus = LocalFocusManager.current
    var name by remember(index) { mutableStateOf(space.name) }
    var prompt by remember(index) { mutableStateOf(space.prompt) }
    var newProject by remember(index) { mutableStateOf("") }
    var newPerson by remember(index) { mutableStateOf("") }
    // the person being changed (name and role), while their dialog is open
    var editingPerson by remember { mutableStateOf<Person?>(null) }
    var renaming by remember { mutableStateOf<Project?>(null) }
    var removing by remember { mutableStateOf<Project?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    var deleted by remember { mutableStateOf(false) }
    val projects = store.projectsIn(index)
    val tasks = store.tasks.count { it.space == index && !it.done }
    val notes = store.notes.count { it.space == index }
    val nameTaken = store.spaceNameTaken(name, except = index)

    // The name is saved when editing ends (Done, leaving the field or the page), not letter by letter: on the way
    // to "Personal" the space would otherwise be left called "Persona". A name in use goes back to the saved one.
    fun saveName() {
        if (isNew) return
        val saved = spaceOf(index)?.name ?: return
        if (deleted || name == saved) return
        if (!store.updateSpace(index, spaceFor(index).copy(name = name)) && name.isNotBlank()) {
            toaster.show("“${name.trim()}” is already a space")
        }
        name = spaceFor(index).name
    }
    DisposableEffect(index) { onDispose { saveName() } }

    fun create() {
        val n = name.trim()
        when {
            n.isEmpty() -> toaster.show("Give the space a name first")
            nameTaken -> toaster.show("“$n” is already a space")
            else -> {
                val i = store.addSpace(n, draft.palette)
                if (prompt.isNotBlank()) store.updateSpace(i, spaceFor(i).copy(prompt = prompt))
                toaster.show("$n created")
                onCreated(i)
            }
        }
    }

    /** A change of colour or prompt: kept in the draft, or saved at once for a space that exists. */
    fun change(s: Space) {
        if (isNew) draft = s else store.updateSpace(index, s)
    }

    fun addPerson() {
        val n = newPerson.trim()
        if (n.isEmpty()) return
        if (!store.addPerson(index, n)) {
            toaster.show("“$n” is already here")
            return
        }
        newPerson = ""
    }

    // names are unique in a space ("Charity dinner" and "charity-dinner" are the same project)
    val projectTaken = newProject.isNotBlank() && store.projectNameTaken(index, newProject)
    fun addProject() {
        val n = newProject.trim()
        if (n.isEmpty()) return
        if (projectTaken) {
            toaster.show("“$n” is already a project here")
            return
        }
        store.addProject(index, n)
        newProject = ""
    }

    val h = space.header
    Column(Modifier.fillMaxSize().background(h.bg)) {
        Column(
            Modifier
                .statusBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RoundIconButton(AppIcons.Back, if (isNew) "Back, without creating the space" else "Back", onBack, background = h.fill, tint = h.fg)
                Spacer(Modifier.weight(1f))
                if (isNew) {
                    Pill(onClick = { create() }, background = h.strong, height = 44.dp, startPad = 16.dp, endPad = 18.dp) {
                        Icon(AppIcons.Check, null, tint = h.onStrong, modifier = Modifier.size(18.dp))
                        Text("Create", color = h.onStrong, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            BasicTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                textStyle = TextStyle(color = h.title, fontSize = 36.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
                cursorBrush = SolidColor(h.title),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { if (!it.isFocused) saveName() }
                    .semantics { contentDescription = "Space name" },
                decorationBox = { inner ->
                    Box {
                        if (name.isEmpty()) Text("Space name", color = h.title.copy(alpha = 0.6f), fontSize = 36.sp, fontWeight = FontWeight.Bold)
                        inner()
                    }
                },
            )
            if (nameTaken) {
                Text(
                    "“${name.trim()}” is already a space: pick another name",
                    color = h.fg, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            } else if (isNew) {
                Text("A new space: name it, pick its colour, then Create.", color = h.fg.copy(alpha = 0.85f), fontSize = 14.sp)
            } else {
                Text(
                    "$tasks open tasks · $notes " + (if (notes == 1) "note" else "notes") + " · ${projects.size} " + (if (projects.size == 1) "project" else "projects"),
                    color = h.fg.copy(alpha = 0.85f), fontSize = 14.sp,
                )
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
            SectionTitle("Colour")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Palettes.forEachIndexed { i, p ->
                    val on = space.palette == i
                    Box(
                        Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(p.main)
                            .border(if (on) 3.dp else 0.dp, if (on) p.container else Color.Transparent, CircleShape)
                            .clickable(role = Role.RadioButton) { change(space.copy(palette = i)) }
                            .semantics { contentDescription = if (on) "Colour ${i + 1}, selected" else "Colour ${i + 1}" },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (on) Icon(AppIcons.CheckBold, null, tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }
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
                    change(space.copy(prompt = it))
                },
                placeholder = { Text("e.g. The thesis comes first. Reading groups can wait.") },
                minLines = 3,
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = space.main, cursorColor = space.main),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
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
                val top = rankAll(store.tasks.filter { it.space == index }, store.focusContext()).take(3)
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
                "For now the prompt is read on the phone, by matching words. A future AI will read it as written.",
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
                Text("Group tasks and notes of this space. A project has no subprojects.", color = Ink.Muted, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 4.dp))
            }
            projects.forEach { p ->
                val pt = store.tasks.count { it.projectId == p.id && !it.done }
                val pn = store.notes.count { it.projectId == p.id }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Ink.Chip)
                        .clickable(onClickLabel = "Rename project") { renaming = p }
                        .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(AppIcons.Folder, null, tint = space.main, modifier = Modifier.size(20.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.name, color = Ink.Text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                        Text("$pt open tasks · $pn " + if (pn == 1) "note" else "notes", color = Ink.Muted, fontSize = 13.sp)
                    }
                    RoundIconButton(AppIcons.Trash, "Delete project ${p.name}", { removing = p }, background = Color.Transparent, tint = Ink.Muted)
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

            // the people tasks here can be assigned to (also with @name when writing a task)
            Spacer(Modifier.height(8.dp))
            SectionTitle("People")
            if (space.people.isEmpty()) {
                Text("Who tasks here can be for, and their role here.", color = Ink.Muted, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 4.dp))
            }
            space.people.forEach { p ->
                val person = p.name
                val open = store.tasks.count { it.space == index && it.who == person && !it.done }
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
                        store.removePerson(index, person)?.let { r ->
                            toaster.show(
                                if (r.taskIds.isEmpty()) "$person removed" else "$person removed; their tasks are for nobody now",
                                "Undo",
                            ) { store.restorePerson(r) }
                        }
                    }, background = Color.Transparent, tint = Ink.Muted)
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

            Spacer(Modifier.height(8.dp))
            val canDelete = Spaces.size > 1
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
                            store.spaceIsEmpty(index) -> "It's empty: its projects go with it"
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
        val taken = store.projectNameTaken(index, text, except = p.id)
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("Rename project") },
            text = {
                OutlinedTextField(
                    value = text, onValueChange = { text = it }, singleLine = true, isError = taken,
                    supportingText = if (taken) ({ Text("“${text.trim()}” is already a project here") }) else null,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(enabled = text.isNotBlank() && !taken, onClick = {
                    store.renameProject(p.id, text)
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
                    if (store.editPerson(index, p.name, name, role)) editingPerson = null else toaster.show("“${name.trim()}” is already here")
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editingPerson = null }) { Text("Cancel") } },
        )
    }
    removing?.let { p ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text("Delete “${p.name}”?") },
            text = { Text("Its tasks and notes stay in ${space.name}, without a project.") },
            confirmButton = {
                TextButton(onClick = {
                    removing = null
                    toaster.deleted("Project deleted", store, store.deleteProject(p.id))
                }) { Text("Delete", color = Ink.Danger) }
            },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Cancel") } },
        )
    }
    if (confirmDelete) {
        val empty = store.spaceIsEmpty(index)
        val others = Spaces.map { it.id }.filter { it != index }
        // where its tasks, notes and projects go; null deletes them with the space
        var moveTo by remember(index) { mutableStateOf<SpaceId?>(others.firstOrNull()) }
        fun delete(target: SpaceId?) {
            confirmDelete = false
            val gone = space.name
            if (store.deleteSpace(index, target)) {
                deleted = true
                toaster.deleted(
                    if (target == null || empty) "$gone deleted" else "$gone deleted, everything moved to ${spaceFor(target).name}",
                    store, store.trash.firstOrNull()?.id,
                )
                onBack()
            }
        }
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${space.name}?") },
            text = {
                if (empty) {
                    Text("The space and its projects are removed.")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("It has $tasks open tasks, $notes " + (if (notes == 1) "note" else "notes") + " and ${projects.size} " + (if (projects.size == 1) "project" else "projects") + ". Move them to:")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            others.forEach { i ->
                                val s = spaceFor(i)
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
    Text(text, color = Ink.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp))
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
