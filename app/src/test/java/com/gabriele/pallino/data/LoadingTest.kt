package com.gabriele.pallino.data

import org.junit.Assert.assertEquals
import org.junit.Test

/** What loading the data for one change or one screen reads: only what that change or screen needs. */
class LoadingTest {
    /** [MemoryPersistence] counting what is read from it. */
    private class Counting(private val p: MemoryPersistence = MemoryPersistence()) : Persistence by p {
        var settingReads = 0
        var allSettingsReads = 0

        override fun getSetting(key: String) = p.getSetting(key).also { settingReads++ }
        override fun allSettings() = p.allSettings().also { allSettingsReads++ }
    }

    /** The sample data saved in [p], and the counts started again: what the next load reads. */
    private fun saved(p: Counting = Counting()) = p.apply {
        demoStore(this)
        settingReads = 0
        allSettingsReads = 0
    }

    @Test
    fun thePreferencesAreReadInOneGo() {
        val p = saved()
        p.setSetting("user_first", "Ada")
        p.setSetting("theme", "dark")
        p.setSetting("profileName", "Ada Lovelace")
        val s = editor(p)
        assertEquals(0, p.settingReads)
        assertEquals(1, p.allSettingsReads)
        assertEquals("Ada", s.firstName)
        assertEquals(ThemeMode.Dark, s.theme)
        assertEquals("Ada Lovelace", s.legacyName)
    }
}
