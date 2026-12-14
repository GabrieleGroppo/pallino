package com.gabriele.pallino.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.settings.AppTheme
import com.gabriele.pallino.data.settings.ColourMode

/**
 * Material's colours, for what the app takes from it as is (dialogs, menus, text fields, switches): the warm page and
 * text of [Ink] in both themes, with its cocoa (light) or beige (dark) as the main colour. With Material You they are
 * the wallpaper's, as [Ink]'s. The text is in the theme's [UiFamily] and the corners rounder than Material's ([PallinoShapes]).
 */
@Composable
fun PallinoTheme(content: @Composable () -> Unit) {
    val you = Appearance.you
    val colors = if (you != null) {
        you
    } else if (Appearance.dark) {
        darkColorScheme(
            primary = Ink.Accent,
            onPrimary = Ink.OnAccent,
            primaryContainer = Ink.NeutralContainer,
            onPrimaryContainer = Ink.Text,
            secondary = Ink.Accent,
            onSecondary = Ink.OnAccent,
            secondaryContainer = Ink.NeutralContainer,
            onSecondaryContainer = Ink.Text,
            background = Ink.Surface,
            surface = Ink.Surface,
            surfaceVariant = Ink.Chip,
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
        lightColorScheme(
            primary = Ink.Accent,
            onPrimary = Ink.OnAccent,
            primaryContainer = Ink.NeutralContainer,
            onPrimaryContainer = Ink.Text,
            secondary = Ink.Accent,
            onSecondary = Ink.OnAccent,
            secondaryContainer = Ink.NeutralContainer,
            onSecondaryContainer = Ink.Text,
            background = Ink.Surface,
            surface = Ink.Surface,
            surfaceVariant = Ink.Chip,
            surfaceContainerLowest = Ink.Elevated,
            surfaceContainerLow = Ink.Surface,
            surfaceContainer = Ink.Backdrop,
            surfaceContainerHigh = Ink.Elevated,
            surfaceContainerHighest = Ink.Chip,
            onBackground = Ink.Text,
            onSurface = Ink.Text,
            onSurfaceVariant = Ink.Muted,
            outline = Ink.Outline,
            outlineVariant = Ink.Line,
            error = Ink.Danger,
        )
    }
    val theme = Appearance.appTheme
    val typography = remember(theme) { typography(theme) }
    MaterialTheme(colorScheme = colors, typography = typography, shapes = PallinoShapes, content = content)
}

/** Material's type scale, in the theme's [uiFamily]; the display sizes, the big titles, in its [displayFamily]. */
private fun typography(theme: AppTheme): Typography = Typography().run {
    val uiFamily = theme.uiFamily
    val displayFamily = theme.displayFamily
    fun TextStyle.ui() = copy(fontFamily = uiFamily)
    fun TextStyle.display() = copy(fontFamily = displayFamily)
    Typography(
        displayLarge = displayLarge.display(), displayMedium = displayMedium.display(), displaySmall = displaySmall.display(),
        headlineLarge = headlineLarge.display(), headlineMedium = headlineMedium.ui(), headlineSmall = headlineSmall.ui(),
        titleLarge = titleLarge.ui(), titleMedium = titleMedium.ui(), titleSmall = titleSmall.ui(),
        bodyLarge = bodyLarge.ui(), bodyMedium = bodyMedium.ui(), bodySmall = bodySmall.ui(),
        labelLarge = labelLarge.ui(), labelMedium = labelMedium.ui(), labelSmall = labelSmall.ui(),
    )
}

/** Softer corners than Material's: menus and fields at 12, cards at 20, sheets and dialogs at 28. */
private val PallinoShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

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
 * An open note's text and buttons, under its top row ([noteBarHeader]): on the neutral grey of low colour, with the
 * space's colour on its name, its dot and the main buttons; in extra high colour on its tint ([tintedHeader]), which
 * [noteBackground] paints as a soft gradient.
 */
val Space.noteHeader: Header
    get() = if (Appearance.colour == ColourMode.Extra) tintedHeader else quietHeader

/** Behind an open note's text: [noteHeader]'s grey, or in extra high colour a soft gradient of the space's tint. */
val Space.noteBackground: Brush
    get() = if (Appearance.colour == ColourMode.Extra) Brush.verticalGradient(listOf(container, bg)) else SolidColor(noteHeader.bg)

/** Low colour's header: the page's grey and text. */
private val Space.quietHeader: Header
    get() = Header(
        bg = Ink.Backdrop, fg = Ink.Text, fill = Ink.NeutralContainer, line = Ink.Outline,
        strong = main, onStrong = Color.White, title = ink, accent = main,
    )

/** Extra high colour's note: the space's pale tint with its ink, the main buttons in its colour. */
private val Space.tintedHeader: Header
    get() = Header(
        bg = container, fg = ink, fill = Ink.Surface.copy(alpha = 0.6f), line = ink.copy(alpha = 0.5f),
        strong = main, onStrong = Color.White, title = ink, accent = main,
    )

/** High colour's header: the space's colour, with white on it. */
private val Space.colouredHeader: Header
    get() = Header(
        bg = main, fg = Color.White, fill = OnColorFill, line = Color.White.copy(alpha = 0.7f),
        strong = Color.White, onStrong = dark, title = Color.White, accent = Color.White,
    )

/**
 * The top row of an open note (Back, the space, Pin, Archive, ⋯): in high colour on the space's colour, as the header
 * of the other pages, so that whose note it is shows at a glance; else as the note, on the grey or, in extra high
 * colour, on its tint with the rest of it.
 */
val Space.noteBarHeader: Header
    get() = if (Appearance.colour == ColourMode.High) colouredHeader else noteHeader

/**
 * The side menu, on what is shown: in extra high colour in its space's colour, as its header (with all the spaces, on
 * their colours); in low and high colour on the grey, with the space's colour on its name, its dots and the main
 * buttons.
 */
val Space.menuHeader: Header
    get() = if (Appearance.colour == ColourMode.Extra) colouredHeader else quietHeader

/** The side menu with all the spaces: as [menuHeader], the charcoal in extra high colour, else the grey. */
val NeutralMenuHeader: Header
    get() = neutralHeader(low = Appearance.colour != ColourMode.Extra)

/** The charcoal header of Focus, Profile and "all spaces". */
val NeutralHeader: Header
    get() = neutralHeader(low = Appearance.lowColour)

private fun neutralHeader(low: Boolean): Header =
    if (low) {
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

/**
 * Behind a card of this space (a note, a linked note): a neutral chip, light or dark with the theme, in low and high
 * colour; its tint in extra high colour, where [cardBrush] paints it as a soft gradient.
 */
val Space.cardBg: Color get() = if (Appearance.colour == ColourMode.Extra) container else Ink.Chip

/** What a card is painted with: [cardBg], or in extra high colour a soft gradient of the space's tint, to its fainter one. */
val Space.cardBrush: Brush
    get() = if (Appearance.colour == ColourMode.Extra) Brush.linearGradient(listOf(container, lerp(container, bg, 0.6f))) else SolidColor(cardBg)

/** The fine edge of a card: the space's ink, faint, on its tint in extra high colour; else a faint handle grey. */
val Space.cardEdge: Color
    get() = if (Appearance.colour == ColourMode.Extra) ink.copy(alpha = 0.12f) else Ink.Handle.copy(alpha = if (Appearance.dark) 0.35f else 0.55f)

/** Text on [cardBg]. The space's name and dots keep the space's colour ([Space.ink]) in every mode. */
val Space.onCard: Color get() = if (Appearance.colour == ColourMode.Extra) ink else Ink.Text

/** Behind a wide row of this space (Profile, Top of Focus): its faint tint, or a neutral chip in low colour. */
val Space.rowBg: Color get() = if (Appearance.lowColour) Ink.Chip else bg

/** Translucent black used for controls drawn on a space colour. */
val OnColorFill = Color.Black.copy(alpha = 0.18f)
