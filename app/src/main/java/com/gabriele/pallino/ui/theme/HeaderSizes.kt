package com.gabriele.pallino.ui.theme

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The room the top of a screen takes (Tasks, Notes, Focus, Timeline, a task, a note), the same on all of them. */
object HeaderSizes {
    /** The menu bar's distance from the status bar. */
    val barTop: Dp = 10.dp
    /** The big title of an overview ([com.gabriele.pallino.ui.common.OverviewTitle])… */
    val title: TextUnit = 34.sp
    val titleLine: TextUnit = 38.sp
    /** …its distance from the menu bar… */
    val titleTop: Dp = 4.dp
    /** …and the chips under it: how far from it, how far from the page below, and how tall. */
    val chipsTop: Dp = 14.dp
    val chipsBottom: Dp = 18.dp
    val chip: Dp = 38.dp
    /** A second row of chips (projects, tags, saved filters), and the room between rows. */
    val smallChip: Dp = 34.dp
    val rowGap: Dp = 8.dp
    /** The tabs of Notes: the room above and below their names, their text and icon. */
    val tabPadding: Dp = 10.dp
    val tabText: TextUnit = 15.sp
    val tabIcon: Dp = 18.dp
    /** The title of an open task. */
    val taskTitle: TextUnit = 26.sp
    val taskTitleLine: TextUnit = 32.sp
}
