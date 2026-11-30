package com.gabriele.pallino.ui.common

import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import org.junit.Assert.assertEquals
import org.junit.Test

class CollapsingHeaderStateTest {
    private fun header(offset: Float = 0f) = CollapsingHeaderState(offset).apply { height = 200f }
    private fun CollapsingHeaderState.up(by: Float) = connection.onPreScroll(Offset(0f, -by), NestedScrollSource.UserInput).y
    private fun CollapsingHeaderState.downAtTheStart(by: Float) = connection.onPostScroll(Offset.Zero, Offset(0f, by), NestedScrollSource.UserInput).y

    @Test fun scrollingOnTheHeaderGoesUpBeforeThePage() {
        val h = header()
        assertEquals(-120f, h.up(120f))
        assertEquals(120f, h.offset)
        // only what is left of it, the page scrolls the rest
        assertEquals(-80f, h.up(150f))
        assertEquals(1f, h.collapsed)
        assertEquals(0f, h.up(50f))
    }

    @Test fun itComesBackOnlyWhenThePageIsAtItsStart() {
        val h = header(200f)
        // the page scrolls back first: before it is at its start, nothing is left over for the header
        assertEquals(0f, h.connection.onPreScroll(Offset(0f, 60f), NestedScrollSource.UserInput).y)
        assertEquals(200f, h.offset)
        assertEquals(60f, h.downAtTheStart(60f))
        assertEquals(140f, h.offset)
        assertEquals(140f, h.downAtTheStart(500f))
        assertEquals(0f, h.offset)
        assertEquals(0f, h.downAtTheStart(10f))
    }

    @Test fun aHeaderThatGotShorterIsGoneAtItsNewHeight() {
        val h = header(350f)
        assertEquals(0f, h.up(10f))
        assertEquals(200f, h.offset)
        assertEquals(30f, h.downAtTheStart(30f))
        assertEquals(170f, h.offset)
    }

    /** The bar's title reads how far the header has gone before the header is measured: it must hear of both. */
    @Test fun whatReadsHowFarItHasGoneHearsOfTheHeaderMeasuredAndMoved() {
        val h = CollapsingHeaderState()
        val read = mutableSetOf<Any>()
        Snapshot.observe(readObserver = { read += it }) { h.collapsed }
        assertEquals(2, read.size)
    }
}
