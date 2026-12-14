package com.gabriele.pallino.data.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class ColourModeTest {
    @Test fun lowColourUnlessExtraHighWasChosen() {
        assertEquals(ColourMode.Low, ColourMode.read(null))
        // high colour is gone: it reads as low
        assertEquals(ColourMode.Low, ColourMode.read("high"))
        assertEquals(ColourMode.Low, ColourMode.read("rainbow"))
        assertEquals(ColourMode.Extra, ColourMode.read("extra"))
    }

    @Test fun onlyFireworksShowsAllTheColours() {
        AppTheme.entries.forEach { assertEquals(if (it == AppTheme.Fireworks) ColourMode.Extra else ColourMode.Low, it.colour) }
    }
}
