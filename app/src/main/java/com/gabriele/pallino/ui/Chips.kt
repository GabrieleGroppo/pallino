package com.gabriele.pallino.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gabriele.pallino.data.ME
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.SwipeAction
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.TaskId
import com.gabriele.pallino.data.personInitials
import com.gabriele.pallino.data.whoLabel
import com.gabriele.pallino.logic.DayFilter
import com.gabriele.pallino.logic.NO_PRIORITY
import com.gabriele.pallino.logic.NO_PROJECT
import com.gabriele.pallino.logic.TaskFilters
import com.gabriele.pallino.logic.dateLabel
import com.gabriele.pallino.logic.dayLabel
import com.gabriele.pallino.logic.daysFrom
import com.gabriele.pallino.logic.deadlineLabel
import com.gabriele.pallino.logic.prioMarks
import com.gabriele.pallino.logic.tasks.descendantsOf
import com.gabriele.pallino.logic.tasks.progressOf
import com.gabriele.pallino.ui.theme.*
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/* Chips and choices shared by the overviews (Tasks, Notes) and their filter sheets. */

@Composable
fun ScopeChip(
    name: String, on: Boolean, dot: Color?, strong: Color, onStrong: Color, h: Header, height: Dp = 44.dp, icon: ImageVector? = null,
    asTab: Boolean = false, onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(height / 2)
    val fg = if (on) onStrong else h.fg
    // not chosen: a soft fill of the header with a faint edge; chosen: the strong colour, raised a little
    val back by animateColorAsState(if (on) strong else h.fill, tween(200), label = "chip")
    Row(
        Modifier
            .height(height)
            .then(if (on) Modifier.shadow(6.dp, shape, ambientColor = strong, spotColor = strong) else Modifier)
            .clip(shape)
            .background(back)
            .border(1.dp, if (on) strong else h.line.copy(alpha = 0.35f), shape)
            .then(
                if (asTab) Modifier.selectable(on, role = Role.Tab, onClick = onClick)
                else Modifier.clickable(role = Role.Button, onClick = onClick)
                    .semantics { contentDescription = if (on) "$name, selected" else name }
            )
            .padding(horizontal = if (icon != null) 14.dp else 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (icon != null) 6.dp else 8.dp),
    ) {
        if (dot != null) Box(Modifier.size(10.dp).background(dot, CircleShape))
        if (icon != null) Icon(icon, null, tint = fg, modifier = Modifier.size(16.dp))
        Text(name, color = fg, fontSize = 14.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium)
    }
}

/** A space's chip on header [h]: chosen, it takes the space's own colours, so it shows them on any header. */
@Composable
fun SpaceScopeChip(s: Space, on: Boolean, h: Header, onClick: () -> Unit) {
    val dot = when {
        !Appearance.lowColour -> if (on) s.main else s.pale
        on -> Color.White
        else -> s.main
    }
    ScopeChip(s.name, on, dot, s.header.strong, s.header.onStrong, h, onClick = onClick)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> FilterChoices(title: String, choices: List<Pair<String, T>>, selected: T, accent: Color, onAccent: Color, onPick: (T) -> Unit) {
    Column {
        Text(title, color = Ink.Muted, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            choices.forEach { (n, v) ->
                val on = selected == v
                Box(
                    Modifier
                        .height(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (on) accent else Ink.Chip)
                        .border(1.dp, if (on) accent else Ink.Outline.copy(alpha = 0.3f), RoundedCornerShape(14.dp))
                        .clickable(role = Role.Button) { onPick(v) }
                        .semantics { contentDescription = "$title: " + if (on) "$n, selected" else n }
                        .padding(horizontal = 18.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(n, color = if (on) onAccent else Ink.Text, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                }
            }
        }
    }
}

