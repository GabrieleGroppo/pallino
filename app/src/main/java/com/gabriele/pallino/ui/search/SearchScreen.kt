package com.gabriele.pallino.ui.search

import com.gabriele.pallino.ui.menu.sideMenuTabs

import com.gabriele.pallino.logic.search.SearchType
import com.gabriele.pallino.ui.*
import com.gabriele.pallino.ui.theme.*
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.navigationBars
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.TaskId
import com.gabriele.pallino.logic.whenLabel
import com.gabriele.pallino.ui.notes.NoteGrid

/** Lifecycle boundary; the content below depends only on immutable state and callbacks. */
@Composable
fun SearchRoute(
    viewModel: SearchViewModel, focusRequest: Int,
    onNav: (NavTab) -> Unit, onOpenNote: (NoteId) -> Unit, onOpenTask: (TaskId) -> Unit,
    sideMenu: Boolean = false,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    DisposableEffect(viewModel) { onDispose { viewModel.onHidden() } }
    SearchScreen(state, viewModel::onAction, focusRequest, onNav, onOpenNote, onOpenTask, sideMenu)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    state: SearchUiState, onAction: (SearchAction) -> Unit, focusRequest: Int = 0,
    onNav: (NavTab) -> Unit, onOpenNote: (NoteId) -> Unit, onOpenTask: (TaskId) -> Unit = {},
    /** With the Labs' side menu, Search is opened from the top of the overviews: their tabs at the bottom. */
    sideMenu: Boolean = false,
) {
    val query = state.query
    val r = state.results
    val spaces = state.spaces
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(focusRequest) {
        runCatching { focus.requestFocus(); keyboard?.show() }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Ink.Backdrop)
            .statusBarsPadding(),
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
                        onValueChange = { onAction(SearchAction.QueryChanged(it)) },
                        singleLine = true,
                        textStyle = TextStyle(color = Ink.Text, fontSize = 17.sp),
                        cursorBrush = SolidColor(Ink.Text),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { onAction(SearchAction.Submit); keyboard?.hide() }),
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
                        RoundIconButton(AppIcons.Close, "Clear search", { onAction(SearchAction.Clear) }, size = 40.dp, iconSize = 16.dp, background = Ink.Chip, tint = Ink.Text)
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("All" to SearchType.All, "Tasks" to SearchType.Tasks, "Notes" to SearchType.Notes).forEach { (name, v) ->
                    FilterChip(name, r.type == v, if (r.type == v) Ink.Text else null, onFg = Ink.Surface) { onAction(SearchAction.TypeSelected(v)) }
                }
            }

            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip("All spaces", r.space == null, if (r.space == null) Ink.Text else null, onFg = Ink.Surface) {
                    onAction(SearchAction.SpaceSelected(null))
                }
                spaces.forEach { s ->
                    FilterChip(s.name, r.space == s.id, if (r.space == s.id) s.main else null, dot = if (r.space == s.id) Color.White else s.main) {
                        onAction(SearchAction.SpaceSelected(s.id))
                    }
                }
            }
        }

        // the keyboard covers the navigation bar, which stays where it is: only the results make room for it
        Column(
            Modifier
                .weight(1f)
                .consumeWindowInsets(WindowInsets.navigationBars)
                .consumeWindowInsets(PaddingValues(bottom = NAV_BAR_HEIGHT))
                .imePadding()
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
                            Pill(onClick = { onAction(SearchAction.QueryChanged(a)) }, background = Ink.Elevated, height = 40.dp, startPad = 12.dp, endPad = 14.dp,
                                modifier = Modifier.shadow(1.dp, RoundedCornerShape(20.dp))) {
                                Icon(AppIcons.Sparkle, null, tint = Ink.Text, modifier = Modifier.size(16.dp))
                                Text(a, color = Ink.Text, fontSize = 14.sp)
                            }
                        }
                    }
                }
                if (state.recentSearches.isNotEmpty()) Column {
                    SectionTitle("Recent")
                    state.recentSearches.forEach { t ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onAction(SearchAction.RecentSelected(t)) }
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
                            val c = spaces.firstOrNull { it.id == t.space } ?: return@forEachIndexed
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
                                        whenLabel(t, state.today)?.let { Text("· $it", color = Ink.Muted, fontSize = 13.sp) }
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
                    NoteGrid(state.noteCards, onOpenNote, remember(spaces) { spaces.associateBy { it.id } })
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
            preferences = state.navigation,
            tabs = if (sideMenu) sideMenuTabs(state.navigation) else state.navigation.visible,
            onSelect = { tab ->
                if (tab != NavTab.Search) { focusManager.clearFocus(); keyboard?.hide() }
                onNav(tab)
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** The height of the navigation bar's items (Material's), above the phone's own bar. */
private val NAV_BAR_HEIGHT = 80.dp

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
