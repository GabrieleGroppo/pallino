package me.pallino.ui.spaces

import androidx.compose.ui.graphics.Color
import me.pallino.data.PALETTE_COUNT
import me.pallino.data.Space
import me.pallino.data.spaces.withDistinctPalettes
import me.pallino.ui.theme.main
import org.junit.Assert.assertNotSame
import me.pallino.ui.theme.Palettes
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
        assertNotSame(SpaceShapes.of(2).solid, SpaceShapes.of(2).fill)
        assertSame(SpaceShapes.of(5).solid, SpaceShapes.of(5).fill)
        assertEquals(Color(0xFF00787A), Palettes[5].main)
    }

    @Test fun restoredColoursAreDistinctEvenAfterThePickerRunsOut() {
        val spaces = List(12) { Space("Space $it", it % 4) }.withDistinctPalettes()
        assertEquals(spaces.size, spaces.map { it.main }.distinct().size)
        assertEquals(spaces.size, spaces.map { SpaceShapes.of(it.palette) }.distinct().size)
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
