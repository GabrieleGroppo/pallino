package com.gabriele.pallino.data.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class AppThemeTest {
    @Test fun whoHadMaterialYouOnBeforeThemesHasItsThemeAndTheOthersPallino() {
        assertEquals(AppTheme.MaterialYou, AppTheme.read(null, materialYou = true))
        assertEquals(AppTheme.Pallino, AppTheme.read(null, materialYou = false))
        // once a theme is chosen, the old switch (still written for earlier versions) doesn't count
        assertEquals(AppTheme.Typewriter, AppTheme.read("typewriter", materialYou = true))
        assertEquals(AppTheme.Pallino, AppTheme.read("pallino", materialYou = true))
        AppTheme.entries.forEach { assertEquals(it, AppTheme.read(it.key)) }
        // one from a later version
        assertEquals(AppTheme.Pallino, AppTheme.read("nord"))
    }

    @Test fun notesFollowTheThemeUnlessAFontWasChosen() {
        assertEquals(NoteFont.Theme, NoteFont.read(null))
        assertEquals(NoteFont.Inter, NoteFont.read("inter"))
        assertEquals(NoteFont.Theme, NoteFont.read("from-a-later-version"))
    }
}
