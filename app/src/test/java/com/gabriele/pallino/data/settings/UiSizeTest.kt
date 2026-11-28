package com.gabriele.pallino.data.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class UiSizeTest {
    @Test fun theSizeIsStandardUnlessSmallIsChosen() {
        assertEquals(UiSize.Standard, UiSize.read(null))
        assertEquals(UiSize.Small, UiSize.read("small"))
        assertEquals(UiSize.Standard, UiSize.read("tiny")) // from a newer version
    }
}
