package me.pallino.ui.pool

import android.view.accessibility.AccessibilityManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import me.pallino.ui.AppIcons
import androidx.compose.ui.graphics.vector.ImageVector
import me.pallino.ui.theme.Ink

/** A page beside the others: its name, read aloud, and its icon. */
private class Mark(val name: String, val icon: ImageVector)

/** The pages in the order of [PoolPages]. */
private val PAGES = listOf(Mark("Timeline", AppIcons.Timeline), Mark("Tasks", AppIcons.ListCheck), Mark("Notes", AppIcons.NoteDoc))

/** The icon of page [page] of [PoolPages], at its top: it says which one it is, also read aloud. */
@Composable
internal fun PageMark(page: Int, tint: Color = Ink.Text) = Icon(PAGES[page].icon, PAGES[page].name, tint = tint, modifier = Modifier.size(22.dp))

/** How long they stay once the page is there, in milliseconds: the time to see where one is. */
private const val STAY = 1_000L

/**
 * Which of the pages one is on and what there is at its sides: three small icons over the line, with a stroke under them
 * that follows the finger. They are there only while a page gives way to another and a moment after, then they fade: at
 * rest there is nothing. With the screen read aloud they stay, as they are the pages' only buttons. A tap goes there.
 */
@Composable
internal fun PageMarks(pager: PagerState, modifier: Modifier, onGo: (Int) -> Unit) {
    val context = LocalContext.current
    val read = remember { context.getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled == true }
    var moving by remember { mutableStateOf(false) }
    LaunchedEffect(pager) {
        snapshotFlow { pager.isScrollInProgress }.collectLatest { now ->
            if (!now) delay(STAY)
            moving = now
        }
    }
    AnimatedVisibility(moving || read, modifier, enter = fadeIn(tween(120)), exit = fadeOut(tween(400))) {
        val ink = Ink.Text
        Row(
            Modifier.padding(bottom = 6.dp).clip(CircleShape).background(Ink.Surface.copy(alpha = 0.92f)).selectableGroup().drawBehind {
                val each = size.width / PAGES.size
                val stroke = 14.dp.toPx()
                val x = each * (pager.currentPage + pager.currentPageOffsetFraction + 0.5f)
                val y = size.height - 4.dp.toPx()
                drawLine(ink, Offset(x - stroke / 2, y), Offset(x + stroke / 2, y), 1.5.dp.toPx(), StrokeCap.Round)
            },
        ) {
            PAGES.forEachIndexed { page, mark ->
                val on = page == pager.currentPage
                Box(
                    Modifier.size(width = 40.dp, height = 30.dp).selectable(on, role = Role.Tab) { onGo(page) }.semantics { contentDescription = mark.name },
                    contentAlignment = Alignment.Center,
                ) { Icon(mark.icon, null, tint = if (on) Ink.Text else Ink.Faint, modifier = Modifier.padding(bottom = 3.dp).size(15.dp)) }
            }
        }
    }
}
