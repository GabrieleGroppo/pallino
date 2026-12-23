package me.pallino.ui.pool

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import me.pallino.data.SpaceId
import me.pallino.logic.pool.PoolPlace

/** Where the pool was left, kept by who shows it: the pages come and go, and coming back to it finds it as it was. */
@Stable
class PoolPages internal constructor(internal val pager: PagerState, private val everything: LazyListState) {
    private val spaces = mutableMapOf<SpaceId, LazyListState>()

    /** The place last shown, to go to the top only when it is another. */
    internal var shown: PoolPlace? = null

    /** How far down the list of everything is, or that of [space]. */
    internal fun list(space: SpaceId?): LazyListState = if (space == null) everything else spaces.getOrPut(space) { LazyListState() }

    /** The tasks are what is shown, whatever page was. */
    fun toTasks() = pager.requestScrollToPage(TASKS)

    fun toTimeline() = pager.requestScrollToPage(TIMELINE)

    /** The tasks, with the days at their left and the user at their right. */
    internal companion object {
        const val TIMELINE = 0
        const val TASKS = 1
        const val PROFILE = 2
        const val COUNT = 3
    }
}

@Composable
fun rememberPoolPages(): PoolPages {
    val pager = rememberPagerState(PoolPages.TASKS) { PoolPages.COUNT }
    val everything = rememberLazyListState()
    return remember(pager, everything) { PoolPages(pager, everything) }
}
