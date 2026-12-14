package com.gabriele.pallino.ui.theme

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The room the top of a screen takes (Tasks, Notes, Focus, Timeline, a task, a note) in one size: [HeaderSizes] gives
 * the standard or the small one.
 */
data class HeaderSizeSet(
    /** The menu bar's distance from the status bar. */
    val barTop: Dp,
    /** The big title of an overview ([com.gabriele.pallino.ui.common.OverviewTitle])… */
    val title: TextUnit,
    val titleLine: TextUnit,
    /** …its distance from the menu bar… */
    val titleTop: Dp,
    /** …and the chips under it: how far from it, how far from the page below, and how tall. */
    val chipsTop: Dp,
    val chipsBottom: Dp,
    val chip: Dp,
    /** A second row of chips (projects, tags, saved filters), and the room between rows. */
    val smallChip: Dp,
    val rowGap: Dp,
    /** The tabs of Notes: the room above and below their names, their text and icon. */
    val tabPadding: Dp,
    val tabText: TextUnit,
    val tabIcon: Dp,
    /** The title of an open task. */
    val taskTitle: TextUnit,
    val taskTitleLine: TextUnit,
)

private val Standard = HeaderSizeSet(
    barTop = 12.dp, title = 40.sp, titleLine = 44.sp, titleTop = 8.dp, chipsTop = 20.dp, chipsBottom = 24.dp, chip = 40.dp,
    smallChip = 36.dp, rowGap = 10.dp, tabPadding = 12.dp, tabText = 15.sp, tabIcon = 18.dp, taskTitle = 28.sp, taskTitleLine = 34.sp,
)

// the buttons stay as big as they are, for the finger: the titles get smaller and what is around them closer
private val Small = HeaderSizeSet(
    barTop = 8.dp, title = 24.sp, titleLine = 28.sp, titleTop = 2.dp, chipsTop = 12.dp, chipsBottom = 14.dp, chip = 34.dp,
    smallChip = 32.dp, rowGap = 8.dp, tabPadding = 6.dp, tabText = 14.sp, tabIcon = 16.dp, taskTitle = 22.sp, taskTitleLine = 28.sp,
)

/**
 * The sizes of the top of the screens now: standard, or small ([Appearance.compact], Profile → Size), so that more of
 * the list or the text is seen.
 */
object HeaderSizes {
    private val now: HeaderSizeSet get() = if (Appearance.compact) Small else Standard

    val barTop: Dp get() = now.barTop
    val title: TextUnit get() = now.title
    val titleLine: TextUnit get() = now.titleLine
    val titleTop: Dp get() = now.titleTop
    val chipsTop: Dp get() = now.chipsTop
    val chipsBottom: Dp get() = now.chipsBottom
    val chip: Dp get() = now.chip
    val smallChip: Dp get() = now.smallChip
    val rowGap: Dp get() = now.rowGap
    val tabPadding: Dp get() = now.tabPadding
    val tabText: TextUnit get() = now.tabText
    val tabIcon: Dp get() = now.tabIcon
    val taskTitle: TextUnit get() = now.taskTitle
    val taskTitleLine: TextUnit get() = now.taskTitleLine
}
