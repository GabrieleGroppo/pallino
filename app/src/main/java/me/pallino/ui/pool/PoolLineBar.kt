package me.pallino.ui.pool

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.pallino.data.Space
import me.pallino.logic.pool.PoolPlace
import me.pallino.logic.pool.PoolSuggestion
import me.pallino.logic.pool.slug
import me.pallino.ui.AppIcons
import me.pallino.ui.LocalToday
import me.pallino.ui.theme.Ink
import me.pallino.ui.theme.container
import me.pallino.ui.theme.ink

/**
 * The one line at the bottom of the pool: what is written in it is found, opened, or made a task. Over it, while something is
 * written, what it will be ("Tomorrow 18:00 · #Dinner · Personal") and the projects or the people a "#" or "@" being typed may be; before that, with the cursor
 * on it, the spaces. The button of the spaces is beside it, on its own. On the page of notes it only looks for
 * what there is ([finds]): a note is written on its own page.
 * At its right, where tasks are and until something is written, the button to speak tasks instead ([onSpeak]).
 * To make a task of what is written, its button, or Enter, opens where one is ([onTask]).
 */
@Composable
internal fun PoolLineBar(state: PoolUiState, line: TextFieldValue, finds: Boolean, focus: FocusRequester, switch: SpaceSwitch, onTask: () -> Unit, onSpeak: () -> Unit, onAction: (PoolAction) -> Unit) {
    // a key later the reading is still the last one's: shown on, so nothing blinks while typing
    val reading = state.reading?.takeIf { line.text.isNotBlank() }
    val target = reading?.target
    val hours24 = DateFormat.is24HourFormat(LocalContext.current)
    val opens = reading?.opens?.takeIf { reading.text == line.text }
    val said = if (finds) "Find a note or a task" else "Write a task, or find anything"
    var focused by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        // the spaces come out where these are
        val will = if (finds || switch.open || target == null || opens != null) "" else reading.task?.let { previewOf(it, target, LocalToday.current, hours24, state.spaces.size > 1).ifEmpty { "No date" } } ?: previewOf(target, state.spaces.size > 1)
        if (target != null && will.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SpaceMark(target.space, 12.dp)
                Text(
                    will, color = Ink.Muted, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }
        val offered = if (finds) reading?.suggestions.orEmpty().filter { it.kind == PoolSuggestion.Kind.Tag } else typedSuggestions(reading, line.text)
        if (switch.open) Unit
        else if (focused && line.text.isEmpty() && state.spaces.size > 1) SpacesRow(state, onAction)
        else if (offered.isNotEmpty()) SuggestionsRow(offered, state.spaces, onAction)
        val shape = RoundedCornerShape(28.dp)
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = LinePadding), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // what is looked for goes nowhere: the space is the one shown
            val writes = line.text.isNotBlank() && !finds
            if (state.spaces.size > 1) goesTo(state, reading?.named, writes).let { at ->
                SpaceButton(switch, state.spaces, at, said = if (writes) "Goes in ${goesTo(state, target?.space, true)?.name ?: "a space of yours"}" else "Space: ${at?.name ?: ALL_SPACES}") { pickSpace(it, if (writes) line.text else "", onAction) }
            }
            Row(
                Modifier.weight(1f).clip(shape).background(Ink.Elevated).border(1.5.dp, Ink.Outline, shape)
                    // the whole pill is the field
                    .clickable(remember { MutableInteractionSource() }, indication = null) { focus.requestFocus() }.heightIn(min = 56.dp).padding(start = 18.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LineField(
                    line, { onAction(PoolAction.Written(it)) }, { if (finds || opens != null) onAction(PoolAction.Entered) else if (line.text.isNotBlank()) onTask() }, label = said,
                    hint = if (finds) said else state.tag?.let { "Write or find in #${it.slug}" } ?: state.space?.let { "Write or find in ${it.name}" } ?: "Write, or find anything",
                    dayParts = state.capture.dayParts,
                    modifier = Modifier.weight(1f).padding(vertical = 12.dp).focusRequester(focus).onFocusChanged { focused = it.isFocused; if (it.isFocused) switch.close() },
                )
                if (line.text.isNotEmpty()) {
                    LineButton(AppIcons.Close, "Clear", filled = false) { onAction(PoolAction.Cleared) }
                    if (opens != null) LineButton(AppIcons.ChevronRight, "Open", filled = true) { onAction(PoolAction.Entered) }
                    else if (!finds) LineButton(AppIcons.Plus, "Make it a task", filled = true, onClick = onTask)
                }
            }
            if (line.text.isEmpty() && !finds) SpeakButton(onSpeak)
        }
    }
}

/** A "#" or an "@" being typed at the end: what it may be is offered. */
private val TYPING = Regex("(?<!\\S)[#@]\\S*$")

internal fun typedSuggestions(reading: PoolReading?, text: String): List<PoolSuggestion> = reading?.suggestions.orEmpty().takeIf { TYPING.containsMatchIn(text) }.orEmpty()

@Composable
internal fun SuggestionsRow(offered: List<PoolSuggestion>, spaces: List<Space>, onAction: (PoolAction) -> Unit) = LazyRow(
    Modifier.fillMaxWidth().padding(vertical = 4.dp), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
) { items(offered, key = { it.kind.name + it.label }) { s -> SuggestionChip(s, spaces) { onAction(PoolAction.Suggested(s)) } } }

/** Speaks tasks instead of writing them: Pallino's own dots, as a sound. */
@Composable
private fun SpeakButton(onClick: () -> Unit) {
    Box(
        Modifier.size(56.dp).clip(CircleShape).background(Ink.Elevated).border(1.5.dp, Ink.Outline, CircleShape).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = "Speak tasks" },
        contentAlignment = Alignment.Center,
    ) { VoiceDots(Ink.Accent, Modifier.size(32.dp)) }
}

/** What goes to a note, or makes one, is squared, as a sheet of paper; the filters and the other controls stay round. */
internal val NoteShape = RoundedCornerShape(8.dp)

/** Over the line: a new one of what the page is of. Round for a task, squared for a note. */
@Composable
internal fun NewButton(isNote: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.size(56.dp).shadow(4.dp, if (isNote) NoteShape else CircleShape).background(Ink.Accent).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = if (isNote) "New note" else "New task" },
        contentAlignment = Alignment.Center,
    ) { Icon(AppIcons.Plus, null, tint = Ink.OnAccent, modifier = Modifier.size(24.dp)) }
}

internal const val ALL_SPACES = "All spaces"

/** No space picked for what is written: its words say. */
internal const val ANY_SPACE = "Let Pallino choose"

/** Where one is or, with something [written], where it goes: picked, else what the words call for ([reads]). Words only looked for move nothing. */
internal fun goesTo(state: PoolUiState, reads: Space?, written: Boolean): Space? = if (!written) state.space else state.spaces.firstOrNull { it.id == state.picked } ?: reads ?: state.space

/** With nothing on the line a space is gone to; what is being written goes there, or with none wherever its words say. */
internal fun pickSpace(space: Space?, text: String, onAction: (PoolAction) -> Unit) =
    onAction(if (text.isBlank()) PoolAction.Went(PoolPlace(space?.id)) else PoolAction.LineSpacePicked(space?.id))

/** The spaces to write in, before anything is: a tap goes to one, another leaves it. */
@Composable
private fun SpacesRow(state: PoolUiState, onAction: (PoolAction) -> Unit) = LazyRow(
    Modifier.fillMaxWidth().padding(top = 8.dp), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
) {
    items(state.spaces, key = { it.id.value }) { s ->
        val on = s.id == state.place.space
        Chip(s.name, { onAction(PoolAction.Went(PoolPlace(s.id.takeUnless { on }))) }, background = s.container, ink = s.ink, on = on, chosen = on) { SpaceMark(s, 17.dp) }
    }
}

@Composable
internal fun LineButton(icon: ImageVector, label: String, filled: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Box(Modifier.size(42.dp).background(if (filled) Ink.Accent else Color.Transparent, CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = if (filled) Ink.OnAccent else Ink.Muted, modifier = Modifier.size(if (filled) 22.dp else 19.dp))
        }
    }
}

@Composable
private fun SuggestionChip(s: PoolSuggestion, spaces: List<Space>, onClick: () -> Unit) {
    val space = s.space?.let { id -> spaces.firstOrNull { it.id == id } }
    Chip(s.label, onClick, background = space?.container ?: Ink.Chip, ink = space?.ink ?: Ink.Text)
}

/** A choice to tap, 48 dp to the finger and less to the eye. [chosen], for a filter: whether it is on. */
@Composable
internal fun Chip(
    label: String, onClick: () -> Unit, background: Color = Ink.Chip, ink: Color = Ink.Text, count: Int? = null, on: Boolean = false, said: String? = null, chosen: Boolean? = null,
    /** The icon after the words: what a tap does, when it isn't to choose. */
    end: ImageVector? = null,
    /** What holding it does, said as [holdSaid]. */
    onHold: (() -> Unit)? = null, holdSaid: String? = null, shape: Shape = CircleShape, mark: @Composable (() -> Unit)? = null,
) {
    Box(
        Modifier.heightIn(min = 48.dp).clip(shape).combinedClickable(role = Role.Button, onLongClickLabel = holdSaid, onLongClick = onHold, onClick = onClick)
            .semantics(mergeDescendants = true) { if (said != null) contentDescription = said; if (chosen != null) selected = chosen },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.heightIn(min = 38.dp).background(background, shape).then(if (on) Modifier.border(2.dp, ink, shape) else Modifier).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            mark?.invoke()
            Text(label, color = ink, fontSize = 15.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
            if (count != null && count > 0) Text("$count", color = ink.copy(alpha = 0.72f), fontSize = 13.sp, fontWeight = FontWeight.Medium)
            if (end != null) Icon(end, null, tint = ink, modifier = Modifier.size(16.dp))
        }
    }
}
