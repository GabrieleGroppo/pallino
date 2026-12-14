package com.gabriele.pallino.ui.theme

import com.gabriele.pallino.data.*
import com.gabriele.pallino.data.settings.ColourMode
import com.gabriele.pallino.data.settings.AppTheme
import com.gabriele.pallino.data.settings.NoteFont

import com.gabriele.pallino.ui.theme.*
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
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
        Appearance.colour = ColourMode.High
        Appearance.appTheme = AppTheme.Pallino
        Appearance.wallpaper = null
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
    fun textReadsOnEveryNeutralInBothThemes() = AppTheme.entries.forEach { theme ->
        Appearance.appTheme = theme
        for (dark in listOf(false, true)) {
            Appearance.theme = if (dark) ThemeMode.Dark else ThemeMode.Light
            for (bg in listOf(Ink.Surface, Ink.Elevated, Ink.Chip, Ink.Backdrop)) {
                assertTrue("Text, dark=$dark", contrast(Ink.Text, bg) >= 7f)
                assertTrue("Muted, dark=$dark", contrast(Ink.Muted, bg) >= 4.5f)
                assertTrue("Danger, dark=$dark", contrast(Ink.Danger, bg) >= 4.5f)
            }
            assertTrue("Faint, dark=$dark", contrast(Ink.Faint, Ink.Surface) >= 4.5f)
            // the word pallino on the information sheet: it was white on white in the light theme
            assertTrue("Wordmark, dark=$dark", contrast(Ink.Wordmark, Ink.Elevated) >= 4.5f)
            assertTrue("OnAccent, dark=$dark", contrast(Ink.OnAccent, Ink.Accent) >= 7f)
            assertTrue("Accent on the page, dark=$dark", contrast(Ink.Accent, Ink.Surface) >= 3f)
            assertTrue("Outline, $theme dark=$dark", contrast(Ink.Outline, Ink.Surface) >= 3f)
            assertTrue("white on the neutral header, $theme dark=$dark", contrast(Color.White, Ink.Neutral) >= 7f)
            assertTrue("white on a message, $theme dark=$dark", contrast(Color.White, Ink.Toast) >= 7f)
        }
    }

    @Test
    fun eachThemeHasItsTypefacesAndNotesFollowItUnlessAnotherIsChosen() {
        Appearance.noteFont = NoteFont.Theme
        Appearance.appTheme = AppTheme.Typewriter
        assertEquals(QuattroFamily, UiFamily)
        assertEquals(QuattroFamily, DisplayFamily)
        assertEquals(QuattroFamily, NoteFamily)
        Appearance.appTheme = AppTheme.Pallino
        assertEquals(InterFamily, UiFamily)
        assertEquals(LiterataFamily, DisplayFamily)
        assertEquals(InterFamily, NoteFamily)
        Appearance.noteFont = NoteFont.Literata
        Appearance.appTheme = AppTheme.Typewriter
        assertEquals(LiterataFamily, NoteFamily) // the font chosen for the notes stays
        Appearance.noteFont = NoteFont.Theme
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
        Appearance.colour = ColourMode.Extra
        assertEquals(s.main, s.header.bg)
        Appearance.colour = ColourMode.Low
        assertEquals(Ink.Backdrop, s.header.bg)
        assertEquals(s.main, s.header.strong) // the main button keeps the colour
    }

    @Test
    fun anOpenNoteIsNeutralInHighColourAndOnItsTintInExtraHighWithItsTopRowInTheSpacesColour() {
        val s = Space("S", 2)
        // high colour, as on the web: the header in the space's colour; the note on the grey, its top row on the colour
        Appearance.colour = ColourMode.High
        assertEquals(s.main, s.header.bg)
        assertEquals(Ink.Backdrop, s.noteHeader.bg)
        assertEquals(SolidColor(Ink.Backdrop), s.noteBackground)
        assertEquals(s.ink, s.noteHeader.title)
        assertEquals(s.main, s.noteHeader.strong) // Edit keeps the colour
        assertEquals(s.main, s.noteBarHeader.bg)
        assertEquals(Color.White, s.noteBarHeader.fg)
        // extra high colour: all the note, its top row too, on a soft gradient of its tint, with its ink
        Appearance.colour = ColourMode.Extra
        assertEquals(s.container, s.noteHeader.bg)
        assertEquals(s.ink, s.noteHeader.fg)
        assertTrue(s.noteBackground !is SolidColor)
        assertEquals(s.noteHeader, s.noteBarHeader) // its top row on the tint too
        // low colour: all of it on the grey
        Appearance.colour = ColourMode.Low
        assertEquals(Ink.Backdrop, s.noteHeader.bg)
        assertEquals(s.noteHeader, s.noteBarHeader)
    }

    @Test
    fun noteCardsAreNeutralUnlessExtraHighColourGivesThemTheirTint() {
        val s = Space("S", 3)
        for (colour in listOf(ColourMode.Low, ColourMode.High)) {
            Appearance.colour = colour
            assertEquals(Ink.Chip, s.cardBg)
            assertEquals(SolidColor(Ink.Chip), s.cardBrush)
            assertEquals(Ink.Text, s.onCard)
        }
        Appearance.colour = ColourMode.Extra
        assertEquals(s.container, s.cardBg)
        assertTrue(s.cardBrush !is SolidColor)
        assertEquals(s.ink, s.onCard)
    }

    @Test
    fun extraHighNotesReadOnTheirTintInBothThemes() {
        Appearance.colour = ColourMode.Extra
        for (dark in listOf(false, true)) {
            Appearance.theme = if (dark) ThemeMode.Dark else ThemeMode.Light
            Palettes.indices.forEach { i ->
                val s = Space("S", i)
                val h = s.noteHeader
                // the text on both ends of the gradient, the main buttons on their colour
                assertTrue("text, palette $i, dark=$dark", contrast(h.fg, s.container) >= 6.5f && contrast(h.fg, s.bg) >= 6.5f)
                assertTrue("Edit, palette $i, dark=$dark", contrast(h.onStrong, h.strong) >= 4.5f)
            }
        }
    }

    @Test
    fun lowColourHeadersReadInBothThemes() {
        Appearance.colour = ColourMode.Low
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

    /** Material's own schemes stand for a wallpaper's: Android builds those with the same tones. */
    private val wallpaper = WallpaperColours(lightColorScheme(), darkColorScheme())

    @Test
    fun materialYouTakesTheWallpapersColoursOnlyWhenOnAndAvailable() {
        val before = Ink.Surface
        Appearance.appTheme = AppTheme.MaterialYou // a phone before Android 12: no wallpaper colours, nothing changes
        assertEquals(before, Ink.Surface)
        Appearance.wallpaper = wallpaper
        assertEquals(wallpaper.light.surface, Ink.Surface)
        assertEquals(wallpaper.light.primary, Ink.Accent)
        Appearance.theme = ThemeMode.Dark
        assertEquals(wallpaper.dark.surface, Ink.Surface)
        assertEquals(wallpaper.light.primary, Ink.Neutral) // the header with white on it is the same in both themes
        Appearance.appTheme = AppTheme.Pallino
        assertEquals(DarkSurfaceForTest, Ink.Surface)
    }

    @Test
    fun textReadsOnTheWallpapersColoursInBothThemes() {
        Appearance.wallpaper = wallpaper
        Appearance.appTheme = AppTheme.MaterialYou
        for (dark in listOf(false, true)) {
            Appearance.theme = if (dark) ThemeMode.Dark else ThemeMode.Light
            for (bg in listOf(Ink.Surface, Ink.Elevated, Ink.Chip, Ink.Backdrop, Ink.NeutralContainer)) {
                assertTrue("Text, dark=$dark", contrast(Ink.Text, bg) >= 7f)
                assertTrue("Muted, dark=$dark", contrast(Ink.Muted, bg) >= 4.5f)
                assertTrue("Danger, dark=$dark", contrast(Ink.Danger, bg) >= 4.5f)
            }
            assertTrue("Faint, dark=$dark", contrast(Ink.Faint, Ink.Surface) >= 4.5f)
            assertTrue("Wordmark, dark=$dark", contrast(Ink.Wordmark, Ink.Elevated) >= 4.5f)
            assertTrue("OnAccent, dark=$dark", contrast(Ink.OnAccent, Ink.Accent) >= 4.5f)
            assertTrue("Accent on the page, dark=$dark", contrast(Ink.Accent, Ink.Surface) >= 3f)
            assertTrue("Outline, dark=$dark", contrast(Ink.Outline, Ink.Surface) >= 3f)
            assertTrue("white on the neutral header, dark=$dark", contrast(Color.White, Ink.Neutral) >= 4.5f)
            assertTrue("white on a message, dark=$dark", contrast(Color.White, Ink.Toast) >= 7f)
            Palettes.indices.forEach { i ->
                val s = Space("S", i)
                assertTrue("space ink on the page, palette $i, dark=$dark", contrast(s.ink, Ink.Surface) >= 4.5f)
            }
        }
    }
}

private val DarkSurfaceForTest = Color(0xFF16120F)
