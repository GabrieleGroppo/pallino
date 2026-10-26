package com.gabriele.taskapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabriele.taskapp.data.AppStore
import com.gabriele.taskapp.data.Ink
import com.gabriele.taskapp.data.LineKind
import com.gabriele.taskapp.data.Note
import com.gabriele.taskapp.data.Spaces
import com.gabriele.taskapp.data.Task
import com.gabriele.taskapp.data.dayLabel
import kotlin.math.abs

private val STOP = listOf(
    "what", "whats", "is", "are", "the", "a", "an", "about", "for", "of", "in", "on", "to", "me", "my", "mine",
    "notes", "note", "tasks", "task", "todo", "todos", "to-do", "to-dos", "due", "this", "week", "upcoming",
    "deadline", "deadlines", "assigned", "show", "all", "with", "and", "i", "have",
) + Spaces.map { it.name.lowercase() }

/** The design's "ask" search: keywords plus a few understood phrases (due this week, assigned to me, a space name). */
private class SearchResult(query: String, typeChoice: String, spaceChoice: Int, tasks: List<Task>, notes: List<Note>) {
    private val q = query.trim().lowercase()
    val spaceFromQuery = Spaces.indexOfLast { q.contains(it.name.lowercase()) }
    val space = if (spaceFromQuery >= 0) spaceFromQuery else spaceChoice
    private var qType = ""
    private var pred: ((Task) -> Boolean)? = null
    private var what = ""

    init {
        if (Regex("\\bnotes?\\b").containsMatchIn(q)) qType = "notes"
        if (Regex("\\btasks?\\b|\\bto-?dos?\\b").containsMatchIn(q)) qType = "tasks"
        if (Regex("\\b(due|this week|upcoming|deadlines?)\\b").containsMatchIn(q)) {
            pred = { it.day <= 7 }; what = "tasks due this week"; qType = "tasks"
        }
        if (Regex("assigned to me|\\bmine\\b|\\bmy tasks\\b").containsMatchIn(q)) {
            pred = { it.who == "G" }; what = "tasks assigned to you"; qType = "tasks"
        }
    }

    val type = if (typeChoice == "all" && qType.isNotEmpty()) qType else typeChoice
    private val words = q.replace(Regex("[?!.,’']"), "").split(Regex("\\s+")).filter { it.length > 1 && it !in STOP }
    private fun hit(hay: String) = words.all { hay.lowercase().contains(it) }

    val taskMatches = if (type == "notes") emptyList() else tasks.filter { t ->
        (space < 0 || t.space == space) && (pred?.invoke(t) ?: true) && hit(t.title + " " + t.desc + " " + t.tags.joinToString(" "))
    }
    val noteMatches = if (type == "tasks" || pred != null) emptyList() else notes.filter { n ->
        (space < 0 || n.space == space) && hit(n.title + " " + n.lines.joinToString(" ") { it.text })
    }.sortedByDescending { it.pinned }

    val noQuery = q.isEmpty()
    val showTasks = taskMatches.isNotEmpty() && (!noQuery || type == "tasks")
    val showNotes = noteMatches.isNotEmpty() && (!noQuery || type != "tasks")
    val nothing = !noQuery && taskMatches.isEmpty() && noteMatches.isEmpty()
    val interpretation: String =
        if (q.isNotEmpty() && (pred != null || qType.isNotEmpty() || spaceFromQuery >= 0)) {
            "Showing " + what.ifEmpty { if (qType == "notes") "notes" else if (qType == "tasks") "tasks" else "everything" } +
                (if (spaceFromQuery >= 0) " in " + Spaces[spaceFromQuery].name else "") +
                (if (words.isNotEmpty()) " matching “" + words.joinToString(" ") + "”" else "")
        } else ""
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(store: AppStore, onClose: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var typeChoice by remember { mutableStateOf("all") }
    var spaceChoice by remember { mutableIntStateOf(-1) }
    val focus = remember { FocusRequester() }
    val r = SearchResult(query, typeChoice, spaceChoice, store.tasks, store.notes)
    val latestClose by rememberUpdatedState(onClose)

    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    Column(
        Modifier
            .fillMaxSize()
            .background(Ink.SearchBg)
            .pointerInput(Unit) {
                // swipe left to go back to Capture
                val dist = 60.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    var end = down.position
                    while (true) {
                        val ev = awaitPointerEvent(PointerEventPass.Final)
                        val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                        end = c.position
                        if (!c.pressed) break
                    }
                    val dx = end.x - down.position.x
                    val dy = end.y - down.position.y
                    if (dx < -dist && abs(dx) > abs(dy) * 1.2f) latestClose()
                }
            }
            .statusBarsPadding()
            .imePadding(),
    ) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                RoundIconButton(AppIcons.Back, "Back to capture", onClose, background = Color.Transparent, tint = Ink.Text, iconSize = 22.dp)
                Row(
                    Modifier
                        .weight(1f)
                        .height(52.dp)
                        .shadow(2.dp, RoundedCornerShape(26.dp))
                        .background(Color.White, RoundedCornerShape(26.dp))
                        .padding(start = 16.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(AppIcons.Search, null, tint = Ink.Muted, modifier = Modifier.size(20.dp))
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = TextStyle(color = Ink.Text, fontSize = 17.sp),
                        cursorBrush = SolidColor(Ink.Text),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(focus)
                            .semantics { contentDescription = "Search notes and tasks" },
                        decorationBox = { inner ->
                            Box {
                                if (query.isEmpty()) Text("Search or ask…", color = Ink.Faint, fontSize = 17.sp)
                                inner()
                            }
                        },
                    )
                    if (query.isNotEmpty()) {
                        RoundIconButton(AppIcons.Close, "Clear search", { query = "" }, size = 40.dp, iconSize = 16.dp, background = Ink.Chip, tint = Ink.Text)
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("All" to "all", "Tasks" to "tasks", "Notes" to "notes").forEach { (name, v) ->
                    FilterChip(name, r.type == v, if (r.type == v) Ink.Text else null) { typeChoice = v }
                }
            }

            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip("All spaces", r.space == -1, if (r.space == -1) Ink.Text else null) {
                    spaceChoice = -1
                    if (r.spaceFromQuery >= 0) query = ""
                }
                Spaces.forEachIndexed { i, s ->
                    FilterChip(s.name, r.space == i, if (r.space == i) s.main else null, dot = if (r.space == i) Color.White else s.main) {
                        spaceChoice = i
                        if (r.spaceFromQuery >= 0) query = ""
                    }
                }
            }
        }

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            if (r.noQuery) {
                Column {
                    SectionTitle("Try asking")
                    Spacer(Modifier.height(10.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("What’s due this week?", "Notes about the thesis", "Rotaract tasks assigned to me").forEach { a ->
                            Pill(onClick = { query = a }, background = Color.White, height = 40.dp, startPad = 12.dp, endPad = 14.dp,
                                modifier = Modifier.shadow(1.dp, RoundedCornerShape(20.dp))) {
                                Icon(AppIcons.Sparkle, null, tint = Ink.Text, modifier = Modifier.size(16.dp))
                                Text(a, color = Ink.Text, fontSize = 14.sp)
                            }
                        }
                    }
                }
                Column {
                    SectionTitle("Recent")
                    listOf("passport", "sponsors", "machine learning").forEach { t ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { query = t }
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Icon(AppIcons.History, null, tint = Ink.Muted, modifier = Modifier.size(18.dp))
                            Text(t, color = Ink.Text, fontSize = 15.sp)
                        }
                    }
                }
            }

            if (r.interpretation.isNotEmpty()) {
                Row(Modifier.padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(AppIcons.Sparkle, null, tint = Ink.Text, modifier = Modifier.padding(top = 1.dp).size(16.dp))
                    Text(r.interpretation, color = Ink.Muted, fontSize = 14.sp, lineHeight = 20.sp)
                }
            }

            if (r.showTasks) {
                Column {
                    SectionTitle("Tasks · ${r.taskMatches.size}")
                    Spacer(Modifier.height(10.dp))
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .shadow(1.dp, RoundedCornerShape(20.dp))
                            .background(Color.White, RoundedCornerShape(20.dp))
                            .padding(horizontal = 14.dp),
                    ) {
                        r.taskMatches.forEachIndexed { i, t ->
                            val c = Spaces[t.space]
                            Row(Modifier.padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Box(
                                    Modifier
                                        .padding(top = 1.dp)
                                        .size(20.dp)
                                        .background(if (t.done) c.main else c.container, CircleShape)
                                        .border(2.dp, c.main, CircleShape),
                                )
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(t.title, color = Ink.Text, fontSize = 15.sp, fontWeight = FontWeight.Medium, lineHeight = 20.sp,
                                        textDecoration = if (t.done) TextDecoration.LineThrough else null)
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Box(Modifier.size(8.dp).background(c.main, CircleShape))
                                        Text(c.name, color = c.dark, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                        Text("· " + dayLabel(t.day) + if (t.time.isNotEmpty()) ", ${t.time}" else "", color = Ink.Muted, fontSize = 13.sp)
                                    }
                                }
                            }
                            if (i < r.taskMatches.size - 1) Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Line))
                        }
                    }
                }
            }

            if (r.showNotes) {
                Column {
                    SectionTitle(if (r.noQuery) "Notes" else "Notes · ${r.noteMatches.size}")
                    Spacer(Modifier.height(10.dp))
                    // two-column masonry
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf(0, 1).forEach { col ->
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                r.noteMatches.filterIndexed { i, _ -> i % 2 == col }.forEach { NoteCard(it) }
                            }
                        }
                    }
                }
            }

            if (r.nothing) {
                Text(
                    "Nothing found for “$query”.",
                    color = Ink.Muted, fontSize = 16.sp,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp, horizontal = 16.dp),
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, color = Ink.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp))
}

@Composable
private fun FilterChip(name: String, on: Boolean, onBg: Color?, dot: Color? = null, onClick: () -> Unit) {
    Pill(
        onClick = onClick,
        background = if (on && onBg != null) onBg else Color.White,
        height = 40.dp,
        modifier = (if (on) Modifier else Modifier.shadow(1.dp, RoundedCornerShape(20.dp)))
            .semantics { contentDescription = if (on) "$name, selected" else name },
    ) {
        if (dot != null) Box(Modifier.size(10.dp).background(dot, CircleShape))
        Text(name, color = if (on) Color.White else Ink.Text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun NoteCard(n: Note) {
    val c = Spaces[n.space]
    Box(
        Modifier
            .fillMaxWidth()
            .background(c.container, RoundedCornerShape(18.dp))
            .padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 12.dp),
    ) {
        Column {
            Text(n.title, color = c.dark, fontSize = 15.sp, fontWeight = FontWeight.Bold, lineHeight = 20.sp, modifier = Modifier.padding(end = 18.dp))
            Spacer(Modifier.height(6.dp))
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                n.lines.forEach { l ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        when (l.kind) {
                            LineKind.Todo -> Box(
                                Modifier
                                    .padding(top = 3.dp)
                                    .size(12.dp)
                                    .background(if (l.done) c.dark else Color.Transparent, RoundedCornerShape(3.dp))
                                    .border(1.5.dp, c.dark, RoundedCornerShape(3.dp)),
                            )
                            LineKind.Bullet -> Text("•", color = c.dark, fontSize = 13.sp)
                            LineKind.Paragraph -> {}
                        }
                        Text(l.text, color = c.dark, fontSize = 13.sp, lineHeight = 18.sp,
                            textDecoration = if (l.done) TextDecoration.LineThrough else null)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(8.dp).background(c.main, CircleShape))
                Text(c.name, color = c.dark, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
        }
        if (n.pinned) {
            Icon(AppIcons.PinSmall, "Pinned", tint = c.dark, modifier = Modifier.align(Alignment.TopEnd).size(14.dp))
        }
    }
}
