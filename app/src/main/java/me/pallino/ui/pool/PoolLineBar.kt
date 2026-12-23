package me.pallino.ui.pool

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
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
import me.pallino.data.SpaceId
import me.pallino.logic.pool.PoolSuggestion
import me.pallino.logic.pool.slug
import me.pallino.ui.AppIcons
import me.pallino.ui.LocalToday
import me.pallino.ui.theme.Ink
import me.pallino.ui.theme.main
import me.pallino.ui.theme.container
import me.pallino.ui.theme.ink

/**
 * The one line at the bottom of the pool: what is written in it is added, found or opened. Over it, while something is
 * written, what it will be ("Tomorrow 18:00 · #Dinner · Personal") and what a tap can add.
 */
@Composable
internal fun PoolLineBar(state: PoolUiState, line: TextFieldValue, voice: PoolVoice, focus: FocusRequester, onAction: (PoolAction) -> Unit) {
    // a key later the reading is still the last one's: shown on, so nothing blinks while typing
    val reading = state.reading?.takeIf { line.text.isNotBlank() }
    val target = reading?.target
    val hours24 = DateFormat.is24HourFormat(LocalContext.current)
    val opens = reading?.opens?.takeIf { reading.text == line.text }
    Column(Modifier.fillMaxWidth()) {
        if (target != null && opens == null) reading.task?.let { t ->
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SpaceMark(target.space, 12.dp)
                Text(
                    previewOf(t, target, LocalToday.current, hours24, state.spaces.size > 1).ifEmpty { "No date" }, color = Ink.Muted, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }
        val offered = reading?.suggestions.orEmpty()
        if (offered.isNotEmpty() && !voice.on) LazyRow(
            Modifier.fillMaxWidth().padding(top = 8.dp), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) { items(offered, key = { it.kind.name + it.label }) { s -> SuggestionChip(s, state.spaces) { onAction(PoolAction.Suggested(s)) } } }
        val shape = RoundedCornerShape(28.dp)
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp).clip(shape).background(Ink.Elevated).border(1.5.dp, Ink.Outline, shape)
                // the whole pill is the field
                .clickable(remember { MutableInteractionSource() }, indication = null) { focus.requestFocus() }.heightIn(min = 56.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (state.spaces.size > 1) LineSpace(state, target?.space) { onAction(PoolAction.LineSpacePicked(it)) } else Box(Modifier.size(12.dp))
            if (voice.on) Text(
                voice.heard.ifEmpty { "Listening…" }, color = if (voice.heard.isEmpty()) Ink.Muted else Ink.Text, fontSize = 17.sp, maxLines = 4,
                modifier = Modifier.weight(1f).padding(vertical = 12.dp).semantics { liveRegion = LiveRegionMode.Polite },
            ) else LineField(
                line, { onAction(PoolAction.Written(it)) }, { onAction(PoolAction.Entered) }, label = "Write a task, or find one",
                hint = state.tag?.let { "Add to #${it.slug}, or find in it" } ?: state.space?.let { "Add to ${it.name}, or find in it" } ?: "Write a task, or find one",
                dayParts = state.capture.dayParts,
                modifier = Modifier.weight(1f).padding(vertical = 12.dp).focusRequester(focus),
            )
            if (line.text.isEmpty() || voice.on) LineButton(if (voice.on) AppIcons.Stop else AppIcons.Mic, if (voice.on) "Stop listening" else "Speak a task", filled = voice.on, onClick = voice::toggle)
            else {
                LineButton(AppIcons.Close, "Clear", filled = false) { onAction(PoolAction.Cleared) }
                LineButton(if (opens != null) AppIcons.ChevronRight else AppIcons.Plus, if (opens != null) "Open" else "Add task", filled = true) { onAction(PoolAction.Entered) }
            }
        }
    }
}

@Composable
private fun LineButton(icon: ImageVector, label: String, filled: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Box(Modifier.size(42.dp).background(if (filled) Ink.Accent else Color.Transparent, CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = if (filled) Ink.OnAccent else Ink.Muted, modifier = Modifier.size(if (filled) 22.dp else 19.dp))
        }
    }
}

/** Where the line goes, by its shape: chosen from what is written, or picked here. */
@Composable
private fun LineSpace(state: PoolUiState, goes: Space?, onPick: (SpaceId?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val at = state.spaces.firstOrNull { it.id == state.picked } ?: goes ?: state.space ?: state.tag?.spaces?.singleOrNull()?.let { id -> state.spaces.firstOrNull { it.id == id } }
    Box {
        Box(
            Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = "Choose the space") { open = true }
                .semantics { contentDescription = at?.let { "Goes in ${it.name}" } ?: "Choose the space" },
            contentAlignment = Alignment.Center,
        ) { if (at != null) SpaceMark(at, 24.dp) else Icon(AppIcons.Layers, null, tint = Ink.Muted, modifier = Modifier.size(22.dp)) }
        DropdownMenu(open, { open = false }, containerColor = Ink.Elevated) {
            state.spaces.forEach { s ->
                DropdownMenuItem(
                    text = { Text(s.name + withPeople(s.people.map { it.name }), color = Ink.Text, fontSize = 16.sp) }, onClick = { open = false; onPick(s.id) },
                    leadingIcon = { SpaceMark(s, 20.dp) }, trailingIcon = if (s.id == state.picked) ({ Icon(AppIcons.Check, "Chosen", tint = Ink.Text, modifier = Modifier.size(18.dp)) }) else null,
                )
            }
            if (state.picked != null) DropdownMenuItem(text = { Text("Let Pallino choose", color = Ink.Muted, fontSize = 16.sp) }, onClick = { open = false; onPick(null) })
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
    label: String, onClick: () -> Unit, background: Color = Ink.Chip, ink: Color = Ink.Text, count: Int? = null, on: Boolean = false, said: String? = null, chosen: Boolean? = null, mark: @Composable (() -> Unit)? = null,
) {
    Box(
        Modifier.heightIn(min = 48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { if (said != null) contentDescription = said; if (chosen != null) selected = chosen },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.heightIn(min = 38.dp).background(background, CircleShape).then(if (on) Modifier.border(2.dp, ink, CircleShape) else Modifier).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            mark?.invoke()
            Text(label, color = ink, fontSize = 15.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
            if (count != null && count > 0) Text("$count", color = ink.copy(alpha = 0.72f), fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
    }
}
