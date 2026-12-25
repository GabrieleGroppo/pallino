package me.pallino.ui.pool

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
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
 * is there. Until something is written, the arrow's place is [onSpeak]'s: with [speaks] it is under Rambler, and has the
 * keyboard back as that goes.
 */
@Composable
internal fun NewTaskSheet(state: PoolUiState, line: TextFieldValue, speaks: Boolean, onSpeak: () -> Unit, onAction: (PoolAction) -> Unit, onClose: () -> Unit) {
    val focus = remember { FocusRequester() }
    val clock = LocalClock.current
    val keyboard = LocalSoftwareKeyboardController.current
    var lineHeight by remember { mutableIntStateOf(0) }
    var spacesShown by remember { mutableStateOf(false) }
    val writing = line.text.isNotBlank()
    val reading = state.reading?.takeIf { writing }
    val read = remember(line.text, state.capture.dayParts) { PoolLine(line.text, LocalDateTime.now(clock), state.capture.dayParts) }
    LaunchedEffect(speaks) { if (!speaks) { focus.requestFocus(); keyboard?.show() } }
    PoolSheet("Close the new task", onClose, onTap = { focus.requestFocus() }) {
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
            else LineButton("Speak with Rambler", filled = true, onSpeak) { Icon(AppIcons.Rambler, null, tint = Ink.OnAccent, modifier = Modifier.size(26.dp)) }
        }
    }
    BackHandler(spacesShown) { spacesShown = false }
}
