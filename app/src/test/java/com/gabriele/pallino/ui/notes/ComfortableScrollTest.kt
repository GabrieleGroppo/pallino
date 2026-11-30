package com.gabriele.pallino.ui.notes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** In pixels: a viewport of 1000, lines 50 high, a guard of 60, buttons over the bottom 300 unless said. */
class ComfortableScrollTest {
    private fun scroll(top: Float, scroll: Int, viewport: Int = 1000, covered: Float = 300f, jump: Boolean = false) =
        comfortableScroll(top, top + 50f, scroll, viewport, covered, guard = 60f, jump = jump)

    @Test fun aLineInTheUpperPartStaysWhereItIs() {
        assertNull(scroll(top = 2_300f, scroll = 2_000))
        // as low as it may be: half way down, with half the room under it for what comes next
        assertNull(scroll(top = 2_450f, scroll = 2_000))
    }

    @Test fun writingDownTheTextGoesUpALineAtATime() {
        // the cursor went one line lower than allowed: the page moves by that line only
        assertEquals(2_050, scroll(top = 2_500f, scroll = 2_000))
    }

    @Test fun theButtonsAtTheBottomAreKeptClearOf() {
        // the buttons cover more than half: the line stays above them, not half way down
        assertEquals(2_400 - 350, scroll(top = 2_400f, scroll = 2_000, covered = 600f))
        assertNull(scroll(top = 2_300f, scroll = 2_000, covered = 600f))
    }

    @Test fun aLineScrolledAboveTheTopComesBackUnderTheGuard() {
        assertEquals(1_940, scroll(top = 2_000f, scroll = 2_000))
    }

    @Test fun openedForWritingTheLineGoesAThirdOfTheWayDown() {
        // far below, at the end of a long note
        assertEquals(5_000 - 300, scroll(top = 5_000f, scroll = 0, jump = true))
        // far above: the same
        assertEquals(800 - 300, scroll(top = 800f, scroll = 4_000, jump = true))
        // comfortable already: nothing moves, not even to tidy up
        assertNull(scroll(top = 2_450f, scroll = 2_000, jump = true))
    }

    @Test fun theKeyboardComingTakesTheLineUpIntoTheRoomLeft() {
        // the line was at 450 of 1000; with the keyboard the viewport is 450, buttons over its bottom 120
        val shown = 2_450f
        assertNull(scroll(top = shown, scroll = 2_000))
        assertEquals(2_450 - 135, scroll(top = shown, scroll = 2_000, viewport = 450, covered = 120f, jump = true))
    }

    @Test fun withButtonsOverAlmostAllOfItTheUpperPartIsUsed() {
        // 200 of room, 190 covered: the line can't fit above them, so the upper part is used
        assertEquals(2_000 + 1_000 - 60 - 0, scroll(top = 3_000f, scroll = 2_000, viewport = 200, covered = 190f, jump = true))
    }

    @Test fun theStartOfTheTextCantGoFurtherThanTheTop() {
        assertNull(scroll(top = 0f, scroll = 0))
        // the first line is 300 under the top of the page (the title over it): nothing to scroll back to
        assertEquals(0, comfortableScroll(10f, 60f, 400, 1000, 300f, 60f, jump = false))
    }

    @Test fun noViewportYetNothingToDo() {
        assertNull(scroll(top = 5_000f, scroll = 0, viewport = 0))
    }
}
