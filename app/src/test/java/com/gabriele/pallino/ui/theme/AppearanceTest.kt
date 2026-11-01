package com.gabriele.pallino.ui.theme

import com.gabriele.pallino.data.*

import com.gabriele.pallino.ui.theme.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppearanceTest {
    @After
    fun backToDefaults() {
        Appearance.theme = ThemeMode.System
        Appearance.systemDark = false
        Appearance.lowColour = false
    }

    private fun contrast(a: Color, b: Color): Float {
        val (hi, lo) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (hi + 0.05f) / (lo + 0.05f)
    }

    @Test
    fun theThemeIsTheUsersChoiceOrThePhones() {
        Appearance.systemDark = true
        assertTrue(Appearance.dark) // System by default
        Appearance.theme = ThemeMode.Light
        assertFalse(Appearance.dark)
        Appearance.systemDark = false
        Appearance.theme = ThemeMode.Dark
        assertTrue(Appearance.dark)
    }

    @Test
    fun textReadsOnEveryNeutralInBothThemes() {
        for (dark in listOf(false, true)) {
            Appearance.theme = if (dark) ThemeMode.Dark else ThemeMode.Light
            for (bg in listOf(Ink.Surface, Ink.Elevated, Ink.Chip, Ink.Backdrop)) {
                assertTrue("Text, dark=$dark", contrast(Ink.Text, bg) >= 7f)
                assertTrue("Muted, dark=$dark", contrast(Ink.Muted, bg) >= 4.5f)
                assertTrue("Danger, dark=$dark", contrast(Ink.Danger, bg) >= 4.5f)
            }
            assertTrue("Faint, dark=$dark", contrast(Ink.Faint, Ink.Surface) >= 4.5f)
            assertTrue("OnAccent, dark=$dark", contrast(Ink.OnAccent, Ink.Accent) >= 7f)
            assertTrue("Accent on the page, dark=$dark", contrast(Ink.Accent, Ink.Surface) >= 3f)
            assertTrue("Outline, dark=$dark", contrast(Ink.Outline, Ink.Surface) >= 3f)
        }
    }

    @Test
    fun everySpaceColourReadsInTheDarkTheme() {
        assertEquals(PALETTE_COUNT, Palettes.size)
        Appearance.theme = ThemeMode.Dark
        Palettes.indices.forEach { i ->
            val s = Space("S", i)
            assertTrue("ink on container, palette $i", contrast(s.ink, s.container) >= 6.5f)
            assertTrue("ink on bg, palette $i", contrast(s.ink, s.bg) >= 6.5f)
            assertTrue("ink on the page, palette $i", contrast(s.ink, Ink.Surface) >= 6.5f)
            assertTrue("ink on a chip, palette $i", contrast(s.ink, Ink.Chip) >= 6.5f)
            assertTrue("text on container, palette $i", contrast(Ink.Text, s.container) >= 7f)
            // what sits on a header or a white pill doesn't change with the theme
            assertEquals(Palettes[i].dark, s.dark)
            assertEquals(Palettes[i].container, s.pale)
        }
    }

    @Test
    fun headersKeepTheirColoursUnlessLowColour() {
        val s = Space("S", 0)
        assertEquals(s.main, s.header.bg) // as before low colour: the space's colour with white on it
        assertEquals(Color.White, s.header.fg)
        assertEquals(s.dark, s.header.onStrong)
        assertEquals(Ink.Neutral, NeutralHeader.bg)
        Appearance.lowColour = true
        assertEquals(Ink.Backdrop, s.header.bg)
        assertEquals(s.main, s.header.strong) // the main button keeps the colour
    }

    @Test
    fun lowColourHeadersReadInBothThemes() {
        Appearance.lowColour = true
        for (dark in listOf(false, true)) {
            Appearance.theme = if (dark) ThemeMode.Dark else ThemeMode.Light
            Palettes.indices.forEach { i ->
                val h = Space("S", i).header
                assertTrue("title, palette $i, dark=$dark", contrast(h.title, h.bg) >= 6.5f)
                assertTrue("text on a chip, palette $i, dark=$dark", contrast(h.fg, h.fill) >= 7f)
                assertTrue("main button, palette $i, dark=$dark", contrast(h.onStrong, h.strong) >= 4.5f)
                assertTrue("dots, palette $i, dark=$dark", contrast(h.accent, h.bg) >= 2.5f)
            }
            val n = NeutralHeader
            assertTrue("neutral title, dark=$dark", contrast(n.title, n.bg) >= 7f)
            assertTrue("neutral button, dark=$dark", contrast(n.onStrong, n.strong) >= 7f)
        }
    }
}
