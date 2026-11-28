package com.gabriele.pallino.ui.theme

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The room the top of a screen takes (Tasks, Notes, Focus, Timeline, a task, a note), standard or small
 * ([Appearance.compact], Profile → Size). Small keeps the buttons as big as they are, for the finger: the titles get
 * smaller and what is around them closer, so more of the list or the text is seen.
 */
object HeaderSizes {
    private val small get() = Appearance.compact

    /** The menu bar's distance from the status bar. */
    val barTop: Dp get() = if (small) 8.dp else 12.dp

    /** The big title of an overview ([com.gabriele.pallino.ui.common.OverviewTitle])… */
    val title: TextUnit get() = if (small) 24.sp else 40.sp
    val titleLine: TextUnit get() = if (small) 28.sp else 44.sp

    /** …its distance from the menu bar… */
    val titleTop: Dp get() = if (small) 2.dp else 8.dp

    /** …and the chips under it: how far from it, how far from the page below, and how tall. */
    val chipsTop: Dp get() = if (small) 12.dp else 20.dp
    val chipsBottom: Dp get() = if (small) 14.dp else 24.dp
    val chip: Dp get() = if (small) 34.dp else 40.dp

    /** A second row of chips (projects, tags, saved filters), and the room between rows. */
    val smallChip: Dp get() = if (small) 32.dp else 36.dp
    val rowGap: Dp get() = if (small) 8.dp else 10.dp

    /** The title of an open task. */
    val taskTitle: TextUnit get() = if (small) 22.sp else 28.sp
    val taskTitleLine: TextUnit get() = if (small) 28.sp else 34.sp
}
