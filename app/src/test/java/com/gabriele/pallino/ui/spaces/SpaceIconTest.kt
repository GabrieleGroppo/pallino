package com.gabriele.pallino.ui.spaces

import androidx.compose.ui.graphics.Color
import com.gabriele.pallino.data.PALETTE_COUNT
import com.gabriele.pallino.ui.theme.Palettes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SpaceIconTest {
    @Test fun eachColourHasAShapeOfItsOwn() {
        assertEquals(PALETTE_COUNT, (0 until PALETTE_COUNT).map { SpaceShapes.of(it) }.distinct().size)
        // a colour of a later version takes one of these
        assertSame(SpaceShapes.of(1), SpaceShapes.of(PALETTE_COUNT + 1))
    }

    @Test fun theDotOfAllSpacesIsTheSameWhateverTheirOrder() {
        val (blue, orange, magenta) = Palettes.take(3).map { it.main }
        // across the widest gap, between orange and blue, there is nothing to blend
        assertEquals(listOf(blue, magenta, orange), byHue(listOf(orange, blue, magenta)))
        assertEquals(byHue(listOf(blue, orange, magenta)), byHue(listOf(magenta, blue, orange)))
        assertEquals(listOf(blue), byHue(listOf(blue)))
        assertEquals(emptyList<Color>(), byHue(emptyList()))
    }
}
