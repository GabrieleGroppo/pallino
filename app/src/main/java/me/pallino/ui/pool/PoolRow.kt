package me.pallino.ui.pool

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.pallino.data.ME
import me.pallino.data.Space
import me.pallino.data.Task
import me.pallino.logic.pool.PoolGroup
import me.pallino.logic.pool.placeOf
import me.pallino.logic.prioLabel
import me.pallino.logic.prioMarks
import me.pallino.ui.AppIcons
import me.pallino.data.personInitials
import me.pallino.ui.spaces.SpaceShapes
import me.pallino.ui.theme.Ink
import me.pallino.ui.theme.container
import me.pallino.ui.theme.ink
import me.pallino.ui.theme.main

/** A space's shape in its colours: what stands for it on the pool, where its name isn't. */
@Composable
internal fun SpaceMark(space: Space, size: Dp, modifier: Modifier = Modifier, filled: Boolean = true, checked: Boolean = false) {
    val shape = SpaceShapes.of(space.palette)
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Icon(if (filled && !checked) shape.fill else shape.solid, null, tint = if (filled) space.main else space.container, modifier = Modifier.size(size))
        if (checked) Icon(AppIcons.CheckBold, null, tint = Color.White, modifier = Modifier.size(size * 0.54f))
        if (!filled) Icon(shape.outline, null, tint = space.main, modifier = Modifier.size(size))
    }
}

/** The box to tick a task with, in the shape and colour of its space, so where it is can be told at a glance. */
@Composable
internal fun TaskBox(task: Task, space: Space, onToggle: () -> Unit) {
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Checkbox, onClick = onToggle)
            .semantics {
                contentDescription = "Done: " + task.title
                stateDescription = if (task.done) "Done" else "To do"
            },
        contentAlignment = Alignment.Center,
    ) {
        SpaceMark(space, 24.dp, filled = task.done, checked = task.done)
    }
}

/** How many tasks a section has, at the end of its title and in its colour. */
@Composable
internal fun TasksLeft(count: Int, ink: Color, done: Boolean = false) = Count(count, "$count ${if (done) "done" else "to do"}", ink) {
    if (done) Icon(AppIcons.Check, null, tint = ink, modifier = Modifier.size(15.dp)) else Box(Modifier.size(11.dp).border(2.dp, ink, CircleShape))
}

/** And how many notes. */
@Composable
internal fun NotesCount(count: Int) = Count(count, notesSaid(count), Ink.Muted) { Icon(AppIcons.NoteDoc, null, tint = Ink.Muted, modifier = Modifier.size(15.dp)) }

@Composable
private fun Count(count: Int, said: String, ink: Color, mark: @Composable () -> Unit) = Row(
    // read after the title, as one
    Modifier.clearAndSetSemantics { text = AnnotatedString(said) }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
) {
    mark()
    Text("$count", color = ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
}

/** The title of a section of a list: what its rows have in common, its [date] if it is one, what a tap does ([leads]) and how many they are ([left]). */
@Composable
internal fun SectionLine(title: String, modifier: Modifier = Modifier, ink: Color = Ink.Text, date: String? = null, leads: ImageVector? = null, left: @Composable () -> Unit) = Row(
    Modifier.fillMaxWidth().background(Ink.Surface).then(modifier).padding(start = 24.dp, end = 16.dp, top = 16.dp, bottom = 6.dp).semantics(mergeDescendants = true) { heading() },
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
) {
    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, color = ink, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false).alignByBaseline())
        if (date != null) Text(date, color = Ink.Muted, fontSize = 14.sp, maxLines = 1, modifier = Modifier.alignByBaseline())
        if (leads != null) Icon(leads, null, tint = Ink.Muted, modifier = Modifier.align(Alignment.CenterVertically).size(18.dp))
    }
    left()
}

/** Where the first line of a row has its middle: half the box to tick, which is as tall as a finger. */
private val FirstLine = 24.dp

/**
 * One task: its box, its title, and in small what tells it apart (how urgent, [time], what it is under, who for): at its
 * right when there is room on one line, or under it, so a title is never squeezed, with any size of text.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PoolRow(
    task: Task, space: Space,
    /** When it is, as the section doesn't say already; empty for nothing to add. */
    time: String,
    /** What it is called up with, or null when the page says it. */
    name: String?,
    progress: Pair<Int, Int>?,
    onToggle: () -> Unit, onOpen: () -> Unit,
    /** The words looked for, to mark in the title. */
    words: List<String> = emptyList(),
    late: Boolean = false,
    /** What the section it is in says already, which the row doesn't again. */
    under: PoolGroup? = null,
) {
    val quiet = Ink.Muted
    Row(Modifier.fillMaxWidth().clickable(onClickLabel = "Open", onClick = onOpen).padding(start = 6.dp)) {
        TaskBox(task, space, onToggle)
        Column(Modifier.weight(1f)) {
            TitleAndDetails(
                Modifier.fillMaxWidth().padding(end = 16.dp, bottom = 12.dp),
                title = {
                    Text(
                        marked(task.title, words), color = if (task.done) Ink.Faint else Ink.Text, fontSize = 16.sp, lineHeight = 23.sp, fontWeight = FontWeight.Medium,
                        textDecoration = if (task.done) TextDecoration.LineThrough else null,
                    )
                },
            ) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(9.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                    if (task.prio < 4 && !task.done && under !is PoolGroup.Urgency) Text(
                        prioMarks(task.prio), color = Ink.Danger, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { contentDescription = prioLabel(task.prio) },
                    )
                    if (progress != null) Text("${progress.first}/${progress.second}", color = quiet, fontSize = 13.sp, modifier = Modifier.semantics { contentDescription = "${progress.first} of ${progress.second} subtasks done" })
                    task.recurrence?.let { Icon(AppIcons.Repeat, it.label, tint = quiet, modifier = Modifier.size(14.dp)) }
                    if (time.isNotEmpty()) Text(time, color = if (late) Ink.Danger else quiet, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                    if (name != null && under !is PoolGroup.Of) Text("#$name", color = if (task.done) Ink.Faint else space.ink, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    // yours is what a task is unless it says otherwise
                    if (task.who.isNotEmpty() && task.who != ME && under !is PoolGroup.For) Face(task.who, 24.dp)
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Line))
        }
    }
}

/** [title] with [details] at the end of its line, or under it when they don't both fit on one. */
@Composable
internal fun TitleAndDetails(modifier: Modifier, title: @Composable () -> Unit, details: @Composable () -> Unit) = Layout({ title(); details() }, modifier) { (t, d), constraints ->
    val width = constraints.maxWidth
    val gap = 12.dp.roundToPx()
    val room = Constraints(maxWidth = width)
    val beside = t.maxIntrinsicWidth(Constraints.Infinity) + gap + d.maxIntrinsicWidth(Constraints.Infinity) <= width
    val small = d.measure(room)
    val big = t.measure(if (beside) Constraints(maxWidth = width - gap - small.width) else room)
    // the middle of the title's first line is the middle of the box at its left
    val middle = FirstLine.roundToPx()
    val line = if (big[LastBaseline] == big[FirstBaseline]) big.height else 23.sp.roundToPx()
    val top = (middle - line / 2).coerceAtLeast(0)
    val under = top + big.height + 3.dp.roundToPx()
    val height = if (beside || small.width == 0) top + big.height else under + small.height
    layout(width, height) {
        big.placeRelative(0, top)
        if (beside) small.placeRelative(width - small.width, middle - small.height / 2) else small.placeRelative(0, under)
    }
}

/** Who a task is for, or who else is in a space, by their initials. */
@Composable
internal fun Face(name: String, size: Dp) {
    Box(Modifier.size(size).background(Ink.NeutralContainer, CircleShape).semantics { contentDescription = name }, contentAlignment = Alignment.Center) {
        Text(personInitials(name), color = Ink.Text, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

/** [text] with the [words] found in it standing out. */
@Composable
internal fun marked(text: String, words: List<String>): AnnotatedString {
    if (words.isEmpty()) return AnnotatedString(text)
    val style = SpanStyle(background = Color(0x59F2B705), fontWeight = FontWeight.Bold)
    return buildAnnotatedString {
        append(text)
        words.forEach { w -> placeOf(w, text)?.let { addStyle(style, it.first, it.last + 1) } }
    }
}
