package me.pallino.ui.pool

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.pallino.ui.NavTab
import me.pallino.ui.navigationIcon
import me.pallino.ui.theme.Ink

/** The pages in their order, each by the place it is. */
private val PAGES = listOf(NavTab.Timeline, NavTab.Tasks, NavTab.Notes)

/** The icon of page [page] of [PoolPages]: at its top, and among [PageMarks]. */
@Composable
internal fun PageMark(page: Int, size: Dp = 22.dp, tint: Color = Ink.Text) = Icon(navigationIcon(PAGES[page]), null, tint = tint, modifier = Modifier.size(size))

/** Under the line, small: which of the pages one is on, and what there is at its sides. A tap goes there, as a swipe does. */
@Composable
internal fun PageMarks(shown: Int, onGo: (Int) -> Unit) = Row(
    Modifier.fillMaxWidth().height(34.dp).selectableGroup(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
) {
    PAGES.forEachIndexed { page, tab ->
        val on = page == shown
        val behind by animateColorAsState(if (on) Ink.NeutralContainer else Ink.NeutralContainer.copy(alpha = 0f), label = "page")
        Box(
            Modifier.width(52.dp).height(34.dp).selectable(on, role = Role.Tab) { onGo(page) }.semantics { contentDescription = tab.name },
            contentAlignment = Alignment.TopCenter,
        ) {
            Box(Modifier.width(44.dp).height(26.dp).clip(CircleShape).background(behind), contentAlignment = Alignment.Center) {
                PageMark(page, 17.dp, if (on) Ink.Text else Ink.Muted)
            }
        }
    }
}
