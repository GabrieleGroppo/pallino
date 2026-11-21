package com.gabriele.pallino.ui.focus

import com.gabriele.pallino.data.tid
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReviewQueueTest {
    private val today = ReviewQueue(listOf(tid(1), tid(2), tid(3)))

    @Test fun aSkippedCardComesBackAfterTheOthersInItsOwnPass() {
        val end = today.skip().decided().skip()
        assertNull(end.current)
        assertEquals(listOf(tid(1), tid(3)), end.skipped)
        val again = end.backToSkipped { true }
        assertEquals(2, again.pass)
        assertEquals(listOf(tid(1), tid(3)), again.cards)
        assertEquals(tid(1), again.current)
        assertEquals(tid(3), again.next)
        assertEquals(emptyList<Any>(), again.skipped)
        // each card keeps its place in today's order
        assertEquals(3, again.rankOf(tid(3)))
    }

    @Test fun cardsDoneMeanwhileDontComeBack() {
        val again = today.skip().skip().skip().backToSkipped { it != tid(2) }
        assertEquals(listOf(tid(1), tid(3)), again.cards)
    }

    @Test fun skippingTheLastCardEndsThePassInsteadOfShowingItAgain() {
        val only = ReviewQueue(listOf(tid(1)))
        val end = only.skip()
        assertNull(end.current)
        assertEquals(listOf(tid(1)), end.skipped)
        // with nothing to show, skipping changes nothing
        assertEquals(end, end.skip())
    }
}
