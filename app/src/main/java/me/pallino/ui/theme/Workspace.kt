package me.pallino.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import me.pallino.data.Space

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

    /** Pallino's own places, on Home and in Go to folder: Tasks, Notes and Spaces in the web's colours. */
    val TasksFolder = Color(0xFF477BB9)
    val NotesFolder = Color(0xFFC77C29)
    val SpacesFolder = Color(0xFF438776)
    val FocusFolder = Color(0xFFB9475C)
    val TimelineFolder = Color(0xFF7D5FB2)
    val HomeFolder = Color(0xFF8A6A4F)
    val SearchFolder = Color(0xFF4F63B5)
    val ProfileFolder = Color(0xFF6C7683)
    val AboutFolder = Color(0xFF3B8A9C)
    val ConnectionsFolder = Color(0xFF5F7B3C)

    /** The path's field inside [space], in its colours; outside of them all, the theme's own. */
    fun path(space: Space?): PathInk =
        if (space == null) PathInk(field = Ink.Chip, line = Ink.Line, text = Ink.Text, quiet = Ink.Muted)
        else PathInk(
            field = space.container, line = lerp(space.container, space.main, 0.35f),
            text = space.ink, quiet = lerp(space.ink, space.container, 0.25f),
        )
}

/** The colours of a path: its [field] and the [line] around it, the folder shown ([text]), and the [quiet] ones before it. */
class PathInk(val field: Color, val line: Color, val text: Color, val quiet: Color)
