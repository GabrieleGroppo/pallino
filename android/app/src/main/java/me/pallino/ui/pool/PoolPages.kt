package me.pallino.ui.pool

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import me.pallino.data.SpaceId
import me.pallino.logic.pool.PoolPlace

/** Where the pool was left, kept by who shows it: the pages come and go, and coming back to it finds it as it was. */
@Stable
class PoolPages internal constructor(internal val pager: PagerState, private val everything: LazyListState, user: MutableState<Boolean>) {
    private val spaces = mutableMapOf<SpaceId, LazyListState>()

    /** The place last shown, to go to the top only when it is another. */
    internal var shown: PoolPlace? = null

    /** How far down the list of everything is, or that of [space]. */
    internal fun list(space: SpaceId?): LazyListState = if (space == null) everything else spaces.getOrPut(space) { LazyListState() }

    /** How far down the notes are. */
    internal val notes = LazyStaggeredGridState()

    /** The user's page is over the others: it opens from their picture, and no finger comes across it. */
    internal var onUser by user

    /** The tasks are what is shown, whatever page was. */
    fun toTasks() = to(TASKS)

    fun toNotes() = to(NOTES)

    private fun to(page: Int) {
        onUser = false
        pager.requestScrollToPage(page)
    }

    /** The tasks, with the days at their left and the notes at their right. */
    internal companion object {
        const val TIMELINE = 0
        const val TASKS = 1
        const val NOTES = 2
        const val COUNT = 3
    }
}

@Composable
fun rememberPoolPages(): PoolPages {
    val pager = rememberPagerState(PoolPages.TASKS) { PoolPages.COUNT }
    val everything = rememberLazyListState()
    val user = rememberSaveable { mutableStateOf(false) }
    return remember(pager, everything, user) { PoolPages(pager, everything, user) }
}
