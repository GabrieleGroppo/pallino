package me.pallino.ui.pool

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.pallino.logic.pool.PoolLine
import me.pallino.ui.AppIcons
import me.pallino.ui.LocalClock
import me.pallino.ui.theme.Ink
import me.pallino.ui.theme.container
import me.pallino.ui.theme.ink
import java.time.LocalDateTime

/**
 * Where a task is written, from the bottom and over the keyboard: its words, all it can have ([TaskChips]), and the space it
 * goes to. It holds the same [line] as the bar under the pages, so what was looked for there is here, and what is left here
 * is there. It is part of the page and not a window of its own, for the keyboard to stay up as it comes.
 */
@Composable
internal fun NewTaskSheet(state: PoolUiState, line: TextFieldValue, onAction: (PoolAction) -> Unit, onClose: () -> Unit) {
    val clock = LocalClock.current
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    var lineHeight by remember { mutableIntStateOf(0) }
    var spacesShown by remember { mutableStateOf(false) }
    val writing = line.text.isNotBlank()
    val reading = state.reading?.takeIf { writing }
    val read = remember(line.text, state.capture.dayParts) { PoolLine(line.text, LocalDateTime.now(clock), state.capture.dayParts) }
    LaunchedEffect(Unit) { focus.requestFocus(); keyboard?.show() }
    BackHandler(onBack = onClose)
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.4f)).clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClose).semantics { contentDescription = "Close the new task" })
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(Ink.Surface)
                // a tap beside its fields isn't one on the page under it
                .clickable(remember { MutableInteractionSource() }, indication = null) { focus.requestFocus() }.navigationBarsPadding().imePadding(),
        ) {
            LineField(
                line, { onAction(PoolAction.Written(it)) }, { onAction(PoolAction.Entered) }, label = "The new task", hint = "What needs doing?", dayParts = state.capture.dayParts,
                modifier = Modifier.fillMaxWidth().onSizeChanged { lineHeight = it.height }.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 12.dp).focusRequester(focus), size = 20.sp, maxLines = 5,
            )
            // the projects or the people a "#" or "@" may be come where the chips are: nothing moves
            val typed = typedSuggestions(reading, line.text)
            if (typed.isNotEmpty()) SuggestionsRow(typed, state.spaces, onAction)
            else TaskChips(read, state.tags, goesTo(state, reading?.target?.space, writing), { lineHeight }) { onAction(PoolAction.Written(written(it))) }
            Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 8.dp, top = 4.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (state.spaces.size > 1) Box {
                    val at = goesTo(state, reading?.target?.space, true)
                    Chip(at?.name ?: ANY_SPACE, { spacesShown = !spacesShown }, background = at?.container ?: Ink.Chip, ink = at?.ink ?: Ink.Text, on = spacesShown, said = "Goes in ${at?.name ?: "a space of yours"}", end = AppIcons.ChevronDown, mark = at?.let { { SpaceMark(it, 17.dp) } })
                    if (spacesShown) ChipMenu({ 0 }, onDismiss = { spacesShown = false }) {
                        state.spaces.forEach { s -> MenuChoice(s.name, s.id == at?.id) { spacesShown = false; onAction(PoolAction.LineSpacePicked(s.id)) } }
                        if (state.picked != null) MenuChoice(ANY_SPACE, false, Ink.Muted) { spacesShown = false; onAction(PoolAction.LineSpacePicked(null)) }
                    }
                }
                Spacer(Modifier.weight(1f))
                if (writing) LineButton(AppIcons.ArrowUp, "Add task", filled = true) { onAction(PoolAction.Entered) }
            }
        }
    }
    BackHandler(spacesShown) { spacesShown = false }
}
