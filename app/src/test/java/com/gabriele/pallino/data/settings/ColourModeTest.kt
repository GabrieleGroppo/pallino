package com.gabriele.pallino.data.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class ColourModeTest {
    @Test fun lowColourUntilAnotherIsChosen() {
        assertEquals(ColourMode.Low, ColourMode.read(null, null))
        assertEquals(ColourMode.Low, ColourMode.read(null, "true"))
    }

    @Test fun theSwitchOfTheVersionsBeforeIsHighColour() {
        // "High colour" on: the switch saved lowColour=false, and no choice of three
        assertEquals(ColourMode.High, ColourMode.read(null, "false"))
    }

    @Test fun theChoiceWinsOverTheSwitchKeptForTheVersionsBefore() {
        ColourMode.entries.forEach { assertEquals(it, ColourMode.read(it.key, (it == ColourMode.Low).toString())) }
        assertEquals(ColourMode.Extra, ColourMode.read("extra", "false"))
    }

    @Test fun aChoiceFromANewerVersionReadsAsItsSwitch() {
        assertEquals(ColourMode.High, ColourMode.read("rainbow", "false"))
        assertEquals(ColourMode.Low, ColourMode.read("rainbow", "true"))
    }
}
