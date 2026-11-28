package com.gabriele.pallino.data.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class NotesLayoutTest {
    @Test fun cardsUnlessAListIsChosen() {
        assertEquals(NotesLayout.Grid, NotesLayout.read(null))
        assertEquals(NotesLayout.List, NotesLayout.read("list"))
        assertEquals(NotesLayout.Grid, NotesLayout.read("table")) // from a newer version
    }
}
