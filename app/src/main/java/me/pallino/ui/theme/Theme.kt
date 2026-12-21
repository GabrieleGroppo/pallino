package me.pallino.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import me.pallino.data.Space
import me.pallino.data.settings.AppTheme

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
 * The colours of a header, the top of a screen: a neutral grey with the page's text, a space's colour kept for the
 * title, the dots and the main buttons. Screens take their header's colours from here instead of using the page's and
 * the space's directly.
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

/** The header of a page or a note of this space. */
val Space.header: Header
    get() = Header(
        bg = Ink.Backdrop, fg = Ink.Text, fill = Ink.NeutralContainer, line = Ink.Outline,
        strong = main, onStrong = Color.White, title = ink, accent = main,
    )

/** The header of Focus, Profile and "all spaces": of no space. */
val NeutralHeader: Header
    get() = Header(
        bg = Ink.Backdrop, fg = Ink.Text, fill = Ink.NeutralContainer, line = Ink.Outline,
        strong = Ink.Accent, onStrong = Ink.OnAccent, title = Ink.Text, accent = Ink.Text,
    )

/** Behind a card (a note, a linked note): a neutral chip, light or dark with the theme. */
val Space.cardBg: Color get() = Ink.Chip

/** The fine edge of a card: a faint handle grey. */
val Space.cardEdge: Color get() = Ink.Handle.copy(alpha = if (Appearance.dark) 0.35f else 0.55f)

/** Text on [cardBg]. The space's name and dots have the space's colour ([Space.ink]). */
val Space.onCard: Color get() = Ink.Text

/** Behind a wide row of a space (Profile, its settings): a neutral chip. */
val Space.rowBg: Color get() = Ink.Chip

/** Translucent black used for controls drawn on a space colour. */
val OnColorFill = Color.Black.copy(alpha = 0.18f)
