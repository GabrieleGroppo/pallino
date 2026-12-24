package me.pallino.ui.capture

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import me.pallino.logic.TaskMark
import me.pallino.logic.TaskParse
import me.pallino.ui.notes.TextMark

/** Each thing a task reads in its colour, the ones of the guide on the web: a day blue, a priority red… */
internal fun TaskMark.hue(): Color = when (this) {
    TaskMark.Day -> Color(0xFF3B82F6)
    TaskMark.Time -> Color(0xFF0EA5E9)
    TaskMark.Priority -> Color(0xFFEF4444)
    TaskMark.Tag -> Color(0xFF8B5CF6)
    TaskMark.Project -> Color(0xFFF59E0B)
    TaskMark.Person -> Color(0xFF10B981)
    TaskMark.Duration -> Color(0xFF14B8A6)
    TaskMark.Deadline -> Color(0xFFF97316)
    TaskMark.Reminder -> Color(0xFFEC4899)
    TaskMark.Repeat -> Color(0xFF6366F1)
    TaskMark.Place -> Color(0xFF84CC16)
}

/**
 * What [parse] reads in a task, as the field shows it while it is typed: each in its colour, mixed with the [text]'s
 * so it reads on any background, on a faint one of its own.
 */
internal fun taskTextMarks(parse: TaskParse, text: Color): List<TextMark> = taskTextMarks(parse.marks, text)

/** The same for [marks] read another way (the pool's line). */
internal fun taskTextMarks(marks: List<Pair<TaskMark, IntRange>>, text: Color): List<TextMark> =
    marks.map { (mark, range) -> TextMark(range, lerp(mark.hue(), text, 0.38f), mark.hue().copy(alpha = 0.18f)) }
