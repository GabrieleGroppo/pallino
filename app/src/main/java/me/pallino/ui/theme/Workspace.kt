package me.pallino.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/**
 * The folders' look, as on the web's desktop: the page in the theme's own colour, the path bar and the folders a
 * little into the grey behind cards, hairlines between them. Every theme gets it from its neutrals ([Ink]), so a theme
 * changes these values, not the screens that use them.
 */
object WorkspaceInk {
    /** Behind the overviews, Home and Spaces. */
    val Page: Color get() = Ink.Surface
    /** The path bar and a folder: the page with a little of the grey behind cards. */
    val Toolbar: Color get() = lerp(Ink.Surface, Ink.Backdrop, 0.28f)
    /** Under the path bar, around a folder, between rows. */
    val Line: Color get() = Ink.Line

    /** What sits on the page: its text, its chips and buttons, the chosen ones in the theme's accent. */
    val header: Header
        get() = Header(
            bg = Page, fg = Ink.Text, fill = Ink.Chip, line = Ink.Outline,
            strong = Ink.Accent, onStrong = Ink.OnAccent, title = Ink.Text, accent = Ink.Text,
        )

    /** Home's own folders, in the web's colours. */
    val TasksFolder = Color(0xFF477BB9)
    val NotesFolder = Color(0xFFC77C29)
    val SpacesFolder = Color(0xFF438776)
}
