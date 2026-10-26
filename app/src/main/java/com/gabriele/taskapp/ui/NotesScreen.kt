package com.gabriele.taskapp.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabriele.taskapp.data.AppStore
import com.gabriele.taskapp.data.Ink
import com.gabriele.taskapp.data.Note
import com.gabriele.taskapp.data.Spaces
import com.gabriele.taskapp.logic.continueLists
import com.gabriele.taskapp.logic.noteTags
import com.gabriele.taskapp.logic.toggleTodoLine

@Composable
fun NotesScreen(store: AppStore, onNav: (NavTab) -> Unit, onOpenNote: (Note) -> Unit) {
    var scope by remember { mutableIntStateOf(-1) } // -1 = all spaces
    val sp = if (scope >= 0) Spaces[scope] else null
    val main by animateColorAsState(sp?.main ?: Ink.Neutral, tween(300), label = "scope")
    var tag by remember { mutableStateOf<String?>(null) }
    val inScope = store.notes.filter { scope < 0 || it.space == scope }
    // tags used in this space, most used first
    val tagsHere = inScope.flatMap { noteTags(it.title + " " + it.body).map(String::lowercase) }
        .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
    val activeTag = tag?.takeIf { it in tagsHere }
    val visible = inScope.filter { n -> activeTag == null || noteTags(n.title + " " + n.body).any { it.equals(activeTag, true) } }
    val pinned = visible.filter { it.pinned }
    val others = visible.filter { !it.pinned }

    Column(Modifier.fillMaxSize().background(main)) {
        Column(Modifier.statusBarsPadding()) {
            Column(Modifier.padding(start = 24.dp, end = 20.dp, top = 16.dp)) {
                Text(sp?.name ?: "All notes", color = Color.White, fontSize = 40.sp, lineHeight = 44.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp)
                Text(
                    "${visible.size} " + (if (visible.size == 1) "note" else "notes") + (activeTag?.let { " tagged #$it" } ?: ""),
                    color = Color.White, fontSize = 14.sp, modifier = Modifier.padding(top = 2.dp),
                )
            }
            Row(
                Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = if (tagsHere.isEmpty()) 24.dp else 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ScopeChip("All", scope == -1, null, Ink.Neutral) { scope = -1 }
                Spaces.forEachIndexed { i, s ->
                    ScopeChip(s.name, scope == i, if (scope == i) s.main else s.container, s.dark) { scope = i }
                }
            }
            if (tagsHere.isNotEmpty()) {
                Row(
                    Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(start = 24.dp, end = 24.dp, bottom = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    tagsHere.forEach { t ->
                        val on = activeTag == t
                        Pill(
                            onClick = { tag = if (on) null else t },
                            background = if (on) Color.White else OnColorFill,
                            height = 36.dp,
                            startPad = 12.dp,
                            endPad = 12.dp,
                            modifier = Modifier.semantics { contentDescription = if (on) "#$t, selected" else "Filter by #$t" },
                        ) {
                            Text("#$t", color = if (on) (sp?.dark ?: Ink.Text) else Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
                .background(Color.White)
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (visible.isEmpty()) {
                Text(
                    "No notes here yet. Write one from Add.",
                    color = Ink.Muted, fontSize = 16.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 64.dp, horizontal = 24.dp),
                )
            }
            if (pinned.isNotEmpty()) {
                Text("Pinned", color = Ink.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp))
                NoteGrid(pinned, onOpenNote)
                Spacer(Modifier.height(4.dp))
            }
            if (others.isNotEmpty()) {
                if (pinned.isNotEmpty()) {
                    Text("Others", color = Ink.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp))
                }
                NoteGrid(others, onOpenNote)
            }
        }

        BottomNav(
            selected = NavTab.Notes,
            activeBg = sp?.container ?: Ink.NeutralContainer,
            activeFg = sp?.dark ?: Ink.Text,
            onSelect = onNav,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** One note on its space colour: read with tappable to-dos, or edit the Markdown. */
@Composable
fun NoteDetailScreen(store: AppStore, noteId: Int, toaster: Toaster, onBack: () -> Unit) {
    val note = store.notes.firstOrNull { it.id == noteId }
    if (note == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val c = Spaces[note.space]
    var editing by remember { mutableStateOf(false) }
    var title by remember(noteId) { mutableStateOf(TextFieldValue(note.title, TextRange(note.title.length))) }
    var body by remember(noteId) { mutableStateOf(TextFieldValue(note.body, TextRange(note.body.length))) }

    fun save(t: String = title.text, b: String = body.text) {
        store.updateNote(note.copy(title = t.ifBlank { "Untitled note" }, body = b))
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(c.main)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RoundIconButton(AppIcons.Back, "Back", onBack)
            Pill(onClick = null, background = OnColorFill, height = 36.dp, startPad = 12.dp, endPad = 14.dp) {
                Box(Modifier.size(8.dp).background(Color.White, RoundedCornerShape(4.dp)))
                Text(c.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
            Spacer(Modifier.weight(1f))
            RoundIconButton(
                AppIcons.Pin,
                if (note.pinned) "Unpin" else "Pin",
                { store.updateNote(note.copy(pinned = !note.pinned)) },
                background = if (note.pinned) Color.White else OnColorFill,
                tint = if (note.pinned) c.dark else Color.White,
            )
            RoundIconButton(AppIcons.Trash, "Delete note", {
                store.deleteNote(note.id)
                toaster.show("Note deleted")
                onBack()
            })
        }

        if (editing) {
            BasicTextField(
                value = title,
                onValueChange = { title = it; save(t = it.text) },
                singleLine = true,
                textStyle = TextStyle(color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.SemiBold, lineHeight = 32.sp, letterSpacing = (-0.3).sp),
                cursorBrush = SolidColor(Color.White),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
            BasicTextField(
                value = body,
                onValueChange = { body = continueLists(body, it); save(b = body.text) },
                textStyle = TextStyle(color = Color.White, fontSize = 17.sp, lineHeight = 25.sp),
                cursorBrush = SolidColor(Color.White),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth().weight(1f),
                decorationBox = { inner ->
                    Box {
                        if (body.text.isEmpty()) Text("Write freely. Markdown works here.", color = Color.White.copy(alpha = 0.8f), fontSize = 17.sp)
                        inner()
                    }
                },
            )
        } else {
            Text(note.title, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.SemiBold, lineHeight = 32.sp, letterSpacing = (-0.3).sp)
            NotePreview(note.body, c.main, Modifier.weight(1f)) { line ->
                val nb = toggleTodoLine(note.body, line)
                body = TextFieldValue(nb, TextRange(nb.length))
                save(t = note.title, b = nb)
            }
        }

        // Preview ↔ edit, the same switch as on Capture
        Row(verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.weight(1f))
            Pill(
                onClick = { editing = !editing },
                background = Color.White,
                height = 52.dp,
                startPad = 16.dp,
                endPad = 20.dp,
            ) {
                Icon(if (editing) AppIcons.Eye else AppIcons.Edit, null, tint = c.dark, modifier = Modifier.size(20.dp))
                Text(if (editing) "Preview" else "Edit", color = c.dark, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}
