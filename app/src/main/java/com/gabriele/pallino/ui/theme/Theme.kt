package com.gabriele.pallino.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.settings.ColourMode

/**
 * Material's colours, for what the app takes from it as is (dialogs, menus, text fields, switches). The light
 * theme keeps Material's defaults, as before the dark theme; the dark one takes its surfaces and text from [Ink].
 * With Material You they are the wallpaper's, as [Ink]'s.
 */
@Composable
fun PallinoTheme(content: @Composable () -> Unit) {
    val you = Appearance.you
    val colors = if (you != null) {
        you
    } else if (Appearance.dark) {
        darkColorScheme(
            background = Ink.Surface,
            surface = Ink.Surface,
            surfaceContainerLowest = Ink.Surface,
            surfaceContainerLow = Ink.Elevated,
            surfaceContainer = Ink.Elevated,
            surfaceContainerHigh = Ink.Elevated,
            surfaceContainerHighest = Ink.Chip,
            onBackground = Ink.Text,
            onSurface = Ink.Text,
            onSurfaceVariant = Ink.Muted,
            outline = Ink.Outline,
            outlineVariant = Ink.Line,
            error = Ink.Danger,
        )
    } else {
        MaterialTheme.colorScheme
    }
    MaterialTheme(colorScheme = colors, content = content)
}

/**
 * The colours of a header: the top of a screen, drawn in a space's colour (or the charcoal of Focus and Profile)
 * with white on it. In low colour the header is a neutral grey with the page's text, and the space's colour is
 * kept for the title, the dots and the main buttons. Screens take their header's colours from here instead of
 * using white and the space's colour directly, so the two modes stay in one place.
 */
data class Header(
    /** Behind the header. */
    val bg: Color,
    /** Text and icons on it (lighter text: this with some alpha). */
    val fg: Color,
    /** Behind buttons, chips and cards on it. */
    val fill: Color,
    /** The outline of chips that aren't chosen. */
    val line: Color,
    /** A chosen chip, or the main button, on it… */
    val strong: Color,
    /** …and what is written on that. */
    val onStrong: Color,
    /** The big title, such as the space's name. */
    val title: Color,
    /** Dots and marks that stand for the space. */
    val accent: Color,
)

/** The header in this space's colour. */
val Space.header: Header
    get() = if (Appearance.lowColour) quietHeader else colouredHeader

/**
 * Behind an open note: in extra high colour the space's colour, as its header; else the grey of low colour, with the
 * space's colour on its name, its dot and the main buttons (in high colour [noteEdge] says whose it is).
 */
val Space.noteHeader: Header
    get() = if (Appearance.colour == ColourMode.Extra) colouredHeader else quietHeader

/** Low colour's header: the page's grey and text. */
private val Space.quietHeader: Header
    get() = Header(
        bg = Ink.Backdrop, fg = Ink.Text, fill = Ink.NeutralContainer, line = Ink.Outline,
        strong = main, onStrong = Color.White, title = ink, accent = main,
    )

/** High colour's header: the space's colour, with white on it. */
private val Space.colouredHeader: Header
    get() = Header(
        bg = main, fg = Color.White, fill = OnColorFill, line = Color.White.copy(alpha = 0.7f),
        strong = Color.White, onStrong = dark, title = Color.White, accent = Color.White,
    )

/**
 * The edge of an open note in high colour, in its space's colour: on the grey of the note, it says at a glance whose it
 * is (as Pallino on the web, on a phone a band at the top). Null in low colour, where nothing marks it, and in extra
 * high colour, where the whole note is in it.
 */
val Space.noteEdge: Color? get() = if (Appearance.colour == ColourMode.High) main else null

/** The charcoal header of Focus, Profile and "all spaces". */
val NeutralHeader: Header
    get() = if (Appearance.lowColour) {
        Header(
            bg = Ink.Backdrop, fg = Ink.Text, fill = Ink.NeutralContainer, line = Ink.Outline,
            strong = Ink.Accent, onStrong = Ink.OnAccent, title = Ink.Text, accent = Ink.Text,
        )
    } else {
        Header(
            bg = Ink.Neutral, fg = Color.White, fill = Color.White.copy(alpha = 0.12f), line = Color.White.copy(alpha = 0.7f),
            strong = Color.White, onStrong = Ink.Neutral, title = Color.White, accent = Color.White,
        )
    }

/** Behind a card of this space (a note, a linked note): its tint, or a neutral chip in low colour. */
val Space.cardBg: Color get() = if (Appearance.lowColour) Ink.Chip else container

/** Text on [cardBg]. The space's name and dots keep the space's colour ([Space.ink]) in both modes. */
val Space.onCard: Color get() = if (Appearance.lowColour) Ink.Text else ink

/** Behind a wide row of this space (Profile, Top of Focus): its faint tint, or a neutral chip in low colour. */
val Space.rowBg: Color get() = if (Appearance.lowColour) Ink.Chip else bg

/** Translucent black used for controls drawn on a space colour. */
val OnColorFill = Color.Black.copy(alpha = 0.18f)
