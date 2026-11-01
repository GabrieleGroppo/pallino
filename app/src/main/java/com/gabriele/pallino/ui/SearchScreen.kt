package com.gabriele.pallino.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabriele.pallino.data.AppStore
import com.gabriele.pallino.data.ME
import com.gabriele.pallino.data.Ink
import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.Spaces
import com.gabriele.pallino.data.whenLabel
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.dayLabel
import kotlinx.coroutines.delay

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
            pred = { t -> listOfNotNull(t.day, t.deadline).any { it <= 7 } }; what = "tasks due this week"; qType = "tasks"
        }
        if (Regex("assigned to me|\\bmine\\b|\\bmy tasks\\b").containsMatchIn(q)) {
            pred = { it.who == ME }; what = "tasks assigned to you"; qType = "tasks"
        }
    }

    val type = if (typeChoice == "all" && qType.isNotEmpty()) qType else typeChoice
    private val words = q.replace(Regex("[?!.,’']"), "").split(Regex("\\s+")).filter { it.length > 1 && it !in STOP }
    private fun hit(hay: String) = words.all { hay.lowercase().contains(it) }

    val taskMatches = if (type == "notes") emptyList() else tasks.filter { t ->
        (space < 0 || t.space == space) && (pred?.invoke(t) ?: true) && hit(t.title + " " + t.desc + " " + t.tags.joinToString(" ") { "#$it" })
    }
    val noteMatches = if (type == "tasks" || pred != null) emptyList() else notes.filter { n ->
        !n.isTemplate && (space < 0 || n.space == space) && hit(n.title + " " + n.body + " " + n.tags.joinToString(" ") { "#$it" })
    }.sortedWith(compareBy({ it.archived }, { !it.pinned })) // archived ones too, after the others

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

/** Kept by the app so opening a search result and coming back doesn't lose the query or scope. */
class SearchState {
    var query by mutableStateOf("")
    var typeChoice by mutableStateOf("all")
    var spaceChoice by mutableIntStateOf(-1)
    var focusRequest by mutableIntStateOf(0)
        private set
    fun requestFocus() { focusRequest++ }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    store: AppStore, onNav: (NavTab) -> Unit, onOpenNote: (Note) -> Unit, onOpenTask: (Int) -> Unit = {},
    state: SearchState = remember { SearchState() },
) {
    val query = state.query
    val typeChoice = state.typeChoice
    val spaceChoice = state.spaceChoice
    val focus = remember { FocusRequester() }
    val r = SearchResult(query, typeChoice, spaceChoice, store.tasks, store.notes)
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current

    // Search results update while typing; wait until the user pauses before recording a query.
    LaunchedEffect(query) {
        if (query.isNotBlank()) { delay(1000); store.recordSearch(query) }
    }
    DisposableEffect(store, state) {
        onDispose { store.recordSearch(state.query) }
    }

    LaunchedEffect(state.focusRequest) {
        runCatching { focus.requestFocus(); keyboard?.show() }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Ink.Backdrop)
            .statusBarsPadding()
            .imePadding(),
    ) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    Modifier
                        .weight(1f)
                        .height(52.dp)
                        .shadow(2.dp, RoundedCornerShape(26.dp))
                        .background(Ink.Elevated, RoundedCornerShape(26.dp))
                        .padding(start = 16.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(AppIcons.Search, null, tint = Ink.Muted, modifier = Modifier.size(20.dp))
                    BasicTextField(
                        value = query,
                        onValueChange = { state.query = it },
                        singleLine = true,
                        textStyle = TextStyle(color = Ink.Text, fontSize = 17.sp),
                        cursorBrush = SolidColor(Ink.Text),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { store.recordSearch(state.query); keyboard?.hide() }),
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
                        RoundIconButton(AppIcons.Close, "Clear search", { store.recordSearch(state.query); state.query = "" }, size = 40.dp, iconSize = 16.dp, background = Ink.Chip, tint = Ink.Text)
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("All" to "all", "Tasks" to "tasks", "Notes" to "notes").forEach { (name, v) ->
                    FilterChip(name, r.type == v, if (r.type == v) Ink.Text else null, onFg = Ink.Surface) { state.typeChoice = v }
                }
            }

            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip("All spaces", r.space == -1, if (r.space == -1) Ink.Text else null, onFg = Ink.Surface) {
                    state.spaceChoice = -1
                    if (r.spaceFromQuery >= 0) { store.recordSearch(state.query); state.query = "" }
                }
                Spaces.forEachIndexed { i, s ->
                    FilterChip(s.name, r.space == i, if (r.space == i) s.main else null, dot = if (r.space == i) Color.White else s.main) {
                        state.spaceChoice = i
                        if (r.spaceFromQuery >= 0) { store.recordSearch(state.query); state.query = "" }
                    }
                }
            }
        }

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            if (r.noQuery) {
                Column {
                    SectionTitle("Try asking")
                    Spacer(Modifier.height(10.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("What’s due this week?", "Notes about the thesis", "Rotaract tasks assigned to me").forEach { a ->
                            Pill(onClick = { state.query = a }, background = Ink.Elevated, height = 40.dp, startPad = 12.dp, endPad = 14.dp,
                                modifier = Modifier.shadow(1.dp, RoundedCornerShape(20.dp))) {
                                Icon(AppIcons.Sparkle, null, tint = Ink.Text, modifier = Modifier.size(16.dp))
                                Text(a, color = Ink.Text, fontSize = 14.sp)
                            }
                        }
                    }
                }
                if (store.recentSearches.isNotEmpty()) Column {
                    SectionTitle("Recent")
                    store.recentSearches.forEach { t ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { store.recordSearch(t); state.query = t }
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
                            .background(Ink.Elevated, RoundedCornerShape(20.dp))
                            .padding(horizontal = 14.dp),
                    ) {
                        r.taskMatches.forEachIndexed { i, t ->
                            val c = Spaces[t.space]
                            Row(
                                Modifier.fillMaxWidth().clickable(onClickLabel = "Open task") { onOpenTask(t.id) }.padding(vertical = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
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
                                        Text(c.name, color = c.ink, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                        whenLabel(t)?.let { Text("· $it", color = Ink.Muted, fontSize = 13.sp) }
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
                    NoteGrid(r.noteMatches, onOpenNote)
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
        BottomNav(
            selected = NavTab.Search, activeBg = Ink.NeutralContainer, activeFg = Ink.Text,
            preferences = store.navigation,
            onSelect = { tab ->
                if (tab != NavTab.Search) { focusManager.clearFocus(); keyboard?.hide() }
                onNav(tab)
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, color = Ink.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp))
}

@Composable
private fun FilterChip(name: String, on: Boolean, onBg: Color?, dot: Color? = null, onFg: Color = Color.White, onClick: () -> Unit) {
    Pill(
        onClick = onClick,
        background = if (on && onBg != null) onBg else Ink.Elevated,
        height = 40.dp,
        modifier = (if (on) Modifier else Modifier.shadow(1.dp, RoundedCornerShape(20.dp)))
            .semantics { contentDescription = if (on) "$name, selected" else name },
    ) {
        if (dot != null) Box(Modifier.size(10.dp).background(dot, CircleShape))
        Text(name, color = if (on) onFg else Ink.Text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}
