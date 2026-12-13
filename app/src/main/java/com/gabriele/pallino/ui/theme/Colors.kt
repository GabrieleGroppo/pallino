package com.gabriele.pallino.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.ThemeMode
import com.gabriele.pallino.data.settings.ColourMode
import com.gabriele.pallino.data.settings.NoteFont
import com.gabriele.pallino.data.settings.UiSize

/** The dark theme's page, which the spaces' dark tones are mixed with (declared before [Palettes], which uses it). */
private val DarkSurface = Color(0xFF16120F)

/**
 * The tones a space is drawn with. [main] is the same in both themes; the dark theme's tones are mixed from it
 * and the dark page ([Ink.Surface]), and stay at 6.5:1 or more for text (checked for every palette).
 */
data class Palette(val main: Color, val container: Color, val bg: Color, val dark: Color) {
    val darkContainer = lerp(DarkSurface, main, 0.30f)
    val darkBg = lerp(DarkSurface, main, 0.14f)
    val darkInk = lerp(main, Color.White, 0.55f)
}

val Palettes = listOf(
    Palette(Color(0xFF2F5FD0), Color(0xFFDCE6FB), Color(0xFFF4F7FE), Color(0xFF14307A)), // blue
    Palette(Color(0xFFB25400), Color(0xFFFDE5CF), Color(0xFFFFF8F2), Color(0xFF5E2C00)), // orange
    Palette(Color(0xFFB3135F), Color(0xFFFADCEA), Color(0xFFFEF6FA), Color(0xFF670A37)), // magenta
    Palette(Color(0xFF1B7F3B), Color(0xFFD5F0DC), Color(0xFFF3FBF5), Color(0xFF0B4220)), // green
    Palette(Color(0xFF6A3FC8), Color(0xFFE6DDFA), Color(0xFFF8F5FE), Color(0xFF341A73)), // purple
    Palette(Color(0xFF00787A), Color(0xFFCDEFEF), Color(0xFFF1FAFA), Color(0xFF003F40)), // teal
    Palette(Color(0xFFC62828), Color(0xFFFADBD8), Color(0xFFFEF5F4), Color(0xFF6B1010)), // red
    Palette(Color(0xFF505866), Color(0xFFE2E5EA), Color(0xFFF6F7F9), Color(0xFF262B33)), // slate
)

/** The tones of a space ([Space.palette], kept in range). */
private val Space.tones get() = Palettes[palette.coerceIn(0, Palettes.lastIndex)]

/** The space's colour: headers, dots, filled buttons (with white on them). */
val Space.main get() = tones.main

/** A tint for chips, cards and the chosen tab: pale on the light page, deep on the dark one. */
val Space.container get() = if (Appearance.dark) tones.darkContainer else tones.container

/** A fainter tint, for large areas. */
val Space.bg get() = if (Appearance.dark) tones.darkBg else tones.bg

/** Text and icons in the space's colour on [container], [bg] or the page. */
val Space.ink get() = if (Appearance.dark) tones.darkInk else tones.dark

/** A deep shade, for text on a white pill drawn over [main]: the same in both themes, like the pill. */
val Space.dark get() = tones.dark

/** The pale tint in both themes, for what is drawn on a header (which doesn't change with the theme). */
val Space.pale get() = tones.container

/**
 * How the app looks. [Ink] and the spaces' tones read it, so every screen follows a change at once.
 * [theme] is the user's choice (a preference); [systemDark] and [wallpaper] come from the phone (MainActivity).
 */
object Appearance {
    var theme by mutableStateOf(ThemeMode.System)
    var systemDark by mutableStateOf(false)
    /** Low, high or extra high colour ([ColourMode]); low unless another is chosen. */
    var colour by mutableStateOf(ColourMode.Default)
    /** Low colour: neutral headers, with a space's colour for its name, dots and main buttons. */
    val lowColour: Boolean get() = colour == ColourMode.Low
    /** Standard or small tops of the screens ([UiSize]): [Sizes] reads it. */
    var size by mutableStateOf(UiSize.Standard)
    val compact: Boolean get() = size == UiSize.Small
    /** Material You: the neutral colours ([Ink]) come from the phone's wallpaper, when it has some ([wallpaper]). */
    var materialYou by mutableStateOf(false)
    /** The wallpaper's colours, null before Android 12. */
    var wallpaper by mutableStateOf<WallpaperColours?>(null)
    /** The typeface of notes ([noteFamily]). */
    var noteFont by mutableStateOf(NoteFont.Default)
    val dark: Boolean
        get() = when (theme) {
            ThemeMode.System -> systemDark
            ThemeMode.Light -> false
            ThemeMode.Dark -> true
        }

    /** The wallpaper's colours in the theme shown, while Material You is on and the phone has them; else null. */
    val you: ColorScheme?
        get() = wallpaper?.takeIf { materialYou }?.let { if (dark) it.dark else it.light }

    /** The wallpaper's light colours, for what looks the same in both themes (the Focus and Profile header). */
    val youLight: ColorScheme?
        get() = wallpaper?.takeIf { materialYou }?.light
}

/**
 * The neutral colours, in the light theme or the dark one: warm, from the brand's beige and brown (paper and cocoa)
 * rather than a cold grey, so that the pages go with the dot and the icon. What is drawn on a space colour (white text, white
 * pills, the dark Focus and Profile headers) looks the same in both themes and doesn't come from here.
 */
object Ink {
    private val dark get() = Appearance.dark
    /** The wallpaper's colours with Material You; each colour below says which of them it takes. */
    private val you get() = Appearance.you

    /** The page: lists, sheets, the bar at the bottom. */
    val Surface get() = you?.surface ?: if (dark) DarkSurface else Color(0xFFFFFCF8)
    /** What floats over the page: sheets, menus, cards on Search, the search field (lighter than the page in the dark). */
    val Elevated get() = you?.let { if (dark) it.surfaceContainerHigh else it.surfaceContainerLowest }
        ?: if (dark) Color(0xFF241E19) else Color.White
    val Text get() = you?.onSurface ?: if (dark) Color(0xFFF4EDE5) else Color(0xFF221A13)
    val Muted get() = you?.onSurfaceVariant ?: if (dark) Color(0xFFC4B8AB) else Color(0xFF584C41)
    val Faint get() = you?.let { lerp(it.onSurfaceVariant, it.outline, 0.5f) } ?: if (dark) Color(0xFF9A8D80) else Color(0xFF74685C)
    val Line get() = you?.surfaceContainerHighest ?: if (dark) Color(0xFF2E2620) else Color(0xFFEFE8DF)
    val Chip get() = you?.surfaceContainerHigh ?: if (dark) Color(0xFF2B241E) else Color(0xFFF3EDE5)
    /** The outline of options that aren't chosen (3:1 on the page). */
    val Outline get() = you?.outline ?: if (dark) Color(0xFF7E7266) else Color(0xFF93877B)
    /** Sheet handles and light borders. */
    val Handle get() = you?.outlineVariant ?: if (dark) Color(0xFF4E443B) else Color(0xFFD3C8BB)
    /**
     * The header of Focus, Profile and "all spaces", with white on it: the same in both themes. With Material You
     * it is the wallpaper's main colour, in its light theme's tone (deep enough for white).
     */
    val Neutral get() = Appearance.youLight?.primary ?: Color(0xFF2B2019)
    /** The chosen tab and neutral chips on the page. */
    val NeutralContainer get() = you?.secondaryContainer ?: if (dark) Color(0xFF3A3129) else Color(0xFFEDE4D8)
    /** Neutral controls on the page (a switch that is on, a chosen option): dark on light, light on dark… */
    val Accent get() = you?.primary ?: if (dark) Color(0xFFE9D6BD) else Neutral
    /** …and what is written on them. */
    val OnAccent get() = you?.onPrimary ?: if (dark) Color(0xFF2B2019) else Color.White
    /** The grey behind cards and sheets: Search, and the headers in low colour. */
    val Backdrop get() = you?.let { if (dark) it.surfaceContainerLowest else it.surfaceContainer }
        ?: if (dark) Color(0xFF110E0B) else Color(0xFFF4EEE6)
    /** Messages at the top and the locked microphone, with white on them in both themes. */
    val Toast get() = Appearance.youLight?.inverseSurface ?: if (dark) Color(0xFF3D342C) else Color(0xFF1E1712)
    val Danger get() = you?.error ?: if (dark) Color(0xFFFF8A80) else Color(0xFFB3261E)
    /** The word pallino on sheets and pages (not on a space's header): the brand's brown, white in the dark. */
    val Wordmark get() = if (dark) Color.White else Brand.Brown
}

/** The pomodoro's tomato in red and green, whatever the theme: on Focus and its Pomodoro page. */
object PomodoroColours {
    /** The tomato, and the focus on the Pomodoro page. */
    val Focus = Color(0xFFE5483B)
    /** Its leaves, and the break. */
    val Break = Color(0xFF34A853)
}

/**
 * Pallino's own colours, apart from the spaces': the logo (a white dot on beige, like the app icon) and the
 * welcome screen. Kept in one place so that the dot and the icon can later become the user's choice.
 * The icon's background is `@color/brand` in the resources: keep it equal to [Beige].
 */
object Brand {
    /** Light brown, beige: around the dot, and the colour of the app. */
    val Beige = Color(0xFFCBAE8B)
    /** The dot. */
    val Dot = Color.White
    /** Dark brown, for text and buttons on [Beige] (7.5:1). */
    val Brown = Color(0xFF2E2014)
}

