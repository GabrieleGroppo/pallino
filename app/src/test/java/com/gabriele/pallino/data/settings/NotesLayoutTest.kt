package com.gabriele.pallino.data.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class NotesLayoutTest {
    @Test fun aListUnlessTheGridIsChosen() {
        assertEquals(NotesLayout.List, NotesLayout.read(null))
        assertEquals(NotesLayout.Grid, NotesLayout.read("grid"))
        assertEquals(NotesLayout.List, NotesLayout.read("table")) // from a newer version
    }
}
