package me.pallino.ui.theme

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The room the top of a screen takes (Tasks, Notes, Focus, Timeline, a task, a note), the same on all of them. */
object HeaderSizes {
    /** The menu bar's distance from the status bar. */
    val barTop: Dp = 10.dp
    /** The chips over a page: how far from the page below. */
    val chipsBottom: Dp = 18.dp
    /** A second row of chips (projects, tags, saved filters), and the room between rows. */
    val smallChip: Dp = 34.dp
    val rowGap: Dp = 8.dp
    /** The title of an open task. */
    val taskTitle: TextUnit = 26.sp
    val taskTitleLine: TextUnit = 32.sp
}
