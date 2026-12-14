package com.gabriele.pallino.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import com.gabriele.pallino.ui.theme.PomodoroColours

/** The design's 24×24 stroke icons, built from the same SVG path data. Tint them with Icon(tint = …). */
object AppIcons {
    private fun stroke(d: String, width: Float = 2f, filled: Boolean = false): ImageVector =
        ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .addPath(
                pathData = addPathNodes(d),
                fill = if (filled) SolidColor(Color.Black) else null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = width,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            .build()

    /** A stroke icon with a filled part over it ([fill], SVG path data too). */
    private fun strokeAndFill(d: String, fill: String, width: Float = 2f): ImageVector =
        ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .addPath(
                pathData = addPathNodes(d),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = width,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            .addPath(pathData = addPathNodes(fill), fill = SolidColor(Color.Black))
            .build()

    private fun circle(cx: Float, cy: Float, r: Float) =
        "M${cx - r} ${cy}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0"

    val Search = stroke("M16.5 10.5a6 6 0 1 1-12 0 6 6 0 0 1 12 0zM15 15l5 5", 2.2f)
    val Sliders = stroke("M4 6h9M17 6h3M4 12h3M11 12h9M4 18h11M19 18h1" + circle(15f, 6f, 2f) + circle(9f, 12f, 2f) + circle(17f, 18f, 2f))
    val UpDown = stroke("M7 9l5-5 5 5M7 15l5 5 5-5", 2.4f)
    val Repeat = stroke("M4 7h12a4 4 0 0 1 4 4M16 3l4 4-4 4M20 17H8a4 4 0 0 1-4-4M8 13l-4 4 4 4")
    val TaskCircle = stroke("M20 12a8 8 0 1 1-16 0 8 8 0 0 1 16 0zM8.5 12l2.5 2.5 4.5-5", 2.2f)
    val Template = stroke("M9 3h10v14M5 7h10v14H5zM8 11h4M8 15h4M8 18h2")
    val NoteDoc = stroke("M6 3h9l4 4v14H6zM14 3v5h5M9 13h7M9 17h5", 2.2f)
    val Bookmark = stroke("M6 3h12v18l-6-4-6 4z", 2.2f)
    val Sparkle = stroke("M12 3l1.8 5.2L19 10l-5.2 1.8L12 17l-1.8-5.2L5 10l5.2-1.8zM19 16l.7 1.8 1.8.7-1.8.7L19 21l-.7-1.8-1.8-.7 1.8-.7z")
    /** The filled half of a task's circle while it is in progress, drawn inside the ring. */
    val HalfDisk = stroke("M12 4a8 8 0 0 1 0 16z", 1f, filled = true)
    /** A circle half filled: "In progress". */
    val InProgress: ImageVector =
        ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .addPath(pathData = addPathNodes(circle(12f, 12f, 9f)), stroke = SolidColor(Color.Black), strokeLineWidth = 2.2f)
            .addPath(pathData = addPathNodes("M12 6a6 6 0 0 1 0 12z"), fill = SolidColor(Color.Black))
            .build()
    val Check = stroke("M5 12l5 5 9-10", 2.6f)
    val CheckBold = stroke("M5 12l5 5 9-10", 3.2f)
    val Key = stroke("M15.5 7.5l3 3L22 7l-3-3M21 2l-9.6 9.6" + circle(7.5f, 15.5f, 5.5f))
    val Lock = stroke("M7 11h10a2 2 0 0 1 2 2v6a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2v-6a2 2 0 0 1 2-2zM8 11V7a4 4 0 0 1 8 0v4", 2.4f)
    /** [Lock] open: a note written in, which the lock on its page makes only read. */
    val Unlock = stroke("M7 11h10a2 2 0 0 1 2 2v6a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2v-6a2 2 0 0 1 2-2zM8 11V7a4 4 0 0 1 7.75-1.4", 2.4f)
    val ChevronUp = stroke("M6 15l6-6 6 6", 2.4f)
    val ChevronDown = stroke("M6 9l6 6 6-6", 2.4f)
    /** Something goes down: a list's ticked items, to its bottom. */
    val ArrowDown = stroke("M12 5v14M6 13l6 6 6-6", 2.4f)
    val ChevronRight = stroke("M9 6l6 6-6 6", 2.4f)
    val ChevronLeft = stroke("M15 6l-6 6 6 6", 2.4f)
    val Subtask = stroke("M5 4v9a3 3 0 0 0 3 3h11M15 12l4 4-4 4")
    val Trash = stroke("M4 7h16M10 11v6M14 11v6M6 7l1 13h10l1-13M9 7V4h6v3")
    val Mic = stroke("M12 3a3 3 0 0 1 3 3v6a3 3 0 0 1-6 0V6a3 3 0 0 1 3-3zM5 11a7 7 0 0 0 14 0M12 18v3")
    val Send = stroke("M12 19V5M6 11l6-6 6 6", 2.4f)
    val Plus = stroke("M12 5v14M5 12h14", 2.2f)
    val ListCheck = stroke("M10 6h10M10 12h10M10 18h10M3.5 6l1.5 1.5L7.5 5M3.5 12l1.5 1.5L7.5 11M3.5 18l1.5 1.5L7.5 17", 2.2f)
    val Back = stroke("M19 12H5M11 6l-6 6 6 6", 2.2f)
    val Close = stroke("M6 6l12 12M18 6L6 18", 2.4f)
    val Clock = stroke(circle(12f, 12f, 9f) + "M12 7v5l3 2")
    /** Timeline: the day's line, with a short task and a longer one hanging on it. */
    val Timeline = stroke("M5 3v18M10 4h8.5a1.5 1.5 0 0 1 0 5H10a1.5 1.5 0 0 1 0-5zM10 12h5.5a1.5 1.5 0 0 1 1.5 1.5v4a1.5 1.5 0 0 1-1.5 1.5H10a1.5 1.5 0 0 1-1.5-1.5v-4A1.5 1.5 0 0 1 10 12z")
    /** How long a task takes. */
    val Hourglass = stroke("M7 3h10M7 21h10M8 3v3a4 4 0 0 0 1.6 3.2L12 11l2.4-1.8A4 4 0 0 0 16 6V3M8 21v-3a4 4 0 0 1 1.6-3.2L12 13l2.4 1.8A4 4 0 0 1 16 18v3")
    /** Pallino Cloud. */
    val Cloud = stroke("M7 18.5h10a4 4 0 0 0 .6-7.96A6 6 0 0 0 6.2 9.6 4.5 4.5 0 0 0 7 18.5z")
    /** Labs: what is still an experiment. */
    val TestTube = stroke("M8.5 3h7M10 3v14.5a2 2 0 0 0 4 0V3M10 12h4")
    val Filter = stroke("M3 6h18M6 12h12M10 18h4")
    val CalSmall = stroke("M6 5h12a2 2 0 0 1 2 2v11a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2zM4 10h16M8 3v4M16 3v4", 2.2f)
    val FlagFilled = stroke("M5 21V4M5 4h11l-2 4 2 4H5", filled = true)

    // tile icons
    val Cal = stroke("M6 5h12a2 2 0 0 1 2 2v11a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2zM4 10h16M8 3v4M16 3v4")
    /** A calendar with room in it for a date, written over it: Today on Timeline. */
    val CalFrame = stroke("M6 5h12a2 2 0 0 1 2 2v11a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2zM4 9h16M8 3v4M16 3v4", 1.8f)
    val Flag = stroke("M5 21V4M5 4h11l-2 4 2 4H5")
    val Bell = stroke("M18 8a6 6 0 0 0-12 0c0 7-3 9-3 9h18s-3-2-3-9M13.73 21a2 2 0 0 1-3.46 0")
    val Tag = stroke("M3 12V4h8l9 9-8 8-9-9zM7.5 8h.01")
    /** A person (of a space, or who a task is for). */
    val Person = stroke("M15.5 8a3.5 3.5 0 1 1-7 0 3.5 3.5 0 0 1 7 0zM5 20c0-3.5 3-6 7-6s7 2.5 7 6")
    val User = stroke("M13.5 8a3.5 3.5 0 1 1-7 0 3.5 3.5 0 0 1 7 0zM3 20c0-3.5 3-6 7-6s7 2.5 7 6M19 8v6M16 11h6")
    val Place = stroke("M12 21s-7-6.2-7-11a7 7 0 0 1 14 0c0 4.8-7 11-7 11zM14.5 10a2.5 2.5 0 1 1-5 0 2.5 2.5 0 0 1 5 0z")
    val Todo = stroke("M4 4h6v6H4zM4 14h6v6H4zM14 7h6M14 17h6M5.5 7.2l1.3 1.3L8.8 6")
    val Eye = stroke("M2 12s3.6-7 10-7 10 7 10 7-3.6 7-10 7S2 12 2 12zM15 12a3 3 0 1 1-6 0 3 3 0 0 1 6 0z")
    val Heading = stroke("M6 4v16M18 4v16M6 12h12")
    val Bold = stroke("M7 4h6a4 4 0 0 1 0 8H7zM7 12h7a4 4 0 0 1 0 8H7z")
    val Italic = stroke("M19 4h-9M14 20H5M15 4L9 20")
    val Bullets = stroke("M9 6h11M9 12h11M9 18h11M4.5 6h.01M4.5 12h.01M4.5 18h.01")
    /** Cards in two columns: Notes ⋯ → Show as grid. */
    val Grid = stroke("M4 4h7v7H4zM13 4h7v7h-7zM4 13h7v7H4zM13 13h7v7h-7z")
    /** A list item one step in, and back out (lists on Add and on the note's page). */
    val Indent = stroke("M4 6h16M11 12h9M4 18h16M4 9.5l3 2.5-3 2.5")
    val Outdent = stroke("M4 6h16M11 12h9M4 18h16M7 9.5l-3 2.5 3 2.5")
    /** The handle a list item is dragged by. */
    val Grip = stroke("M9 7h.01M15 7h.01M9 12h.01M15 12h.01M9 17h.01M15 17h.01", 2.8f)
    /** The callouts of a note ("> [!TIP]"): one for each kind of them. */
    val Info = stroke("M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18zM12 11v5M12 8h.01")
    val Lightbulb = stroke("M9 18h6M10 21h4M12 3a6 6 0 0 0-3.6 10.8c.7.5 1.1 1.3 1.1 2.2h5c0-.9.4-1.7 1.1-2.2A6 6 0 0 0 12 3z")
    val Warning = stroke("M12 3.5 2.5 20h19zM12 10v4M12 17h.01")
    val Danger = stroke("M8 3h8l5 5v8l-5 5H8l-5-5V8zM12 8v5M12 16h.01")
    val Question = stroke("M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18zM9.5 9.5a2.5 2.5 0 1 1 3.5 2.3c-.6.3-1 .9-1 1.6v.6M12 17h.01")
    val Important = stroke("M4 5h16v11H9l-5 4zM12 8v4M12 14.5h.01")
    val Success = stroke("M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18zM8 12l3 3 5-6")
    val Quote = stroke("M10 7H6a2 2 0 0 0-2 2v3h6zM10 12c0 3-1.5 5-4 6M20 7h-4a2 2 0 0 0-2 2v3h6zM20 12c0 3-1.5 5-4 6")
    /** The bar over the keyboard while a note is written: what the web's bar has (Icon.svelte). */
    val Checkbox = stroke("M7 4h10a3 3 0 0 1 3 3v10a3 3 0 0 1-3 3H7a3 3 0 0 1-3-3V7a3 3 0 0 1 3-3zM8 12.5l2.7 2.7L16 9.5")
    val Numbers = stroke("M10 6h10M10 12h10M10 18h10M4 4.5l1.5-.5v4M3.8 11h2.4l-2.4 3h2.4M3.8 16.5h2.4L5 18.2c.8 0 1.3.5 1.3 1.1S5.7 20.5 5 20.5s-1-.2-1.2-.5")
    val Underline = stroke("M7 4v7a5 5 0 0 0 10 0V4M5 20h14")
    val Strike = stroke("M4 12h16M16.5 7.5C16 5.5 14.3 4.5 12 4.5c-2.6 0-4.5 1.3-4.5 3.5 0 1.2.6 2.1 1.7 2.7M7.5 16c.5 2.2 2.3 3.5 4.7 3.5 2.7 0 4.6-1.4 4.6-3.6 0-.7-.2-1.3-.5-1.9")
    val Highlighter = stroke("M14.5 4.5l5 5L11 18H6v-5zM11.5 7.5l5 5M4 21.5h16")
    val Code = stroke("M8 7l-5 5 5 5M16 7l5 5-5 5")
    /** Two sheets, one over the other: a code block copied. */
    val Copy = stroke("M10 9h9a1 1 0 0 1 1 1v10a1 1 0 0 1-1 1h-9a1 1 0 0 1-1-1V10a1 1 0 0 1 1-1zM5 15H4.5a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1h9.5a1 1 0 0 1 1 1v1")
    /** Boxes joined by lines: a diagram. */
    val Diagram = stroke("M4 4h7v5H4zM13 15h7v5h-7zM7.5 9v4h9v2")
    val CodeBlock = stroke("M5 4h14a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2zM9 9l-3 3 3 3M15 9l3 3-3 3")
    val Formula = stroke("M18 6V4H6l6 8-6 8h12v-2")
    val Table = stroke("M5 4h14a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2zM3 10h18M3 15h18M12 4v16")
    val Rule = stroke("M4 12h16")
    val Redo = stroke("M15 14l5-5-5-5M20 9H9a5 5 0 0 0 0 10h3")
    /** A box with its lid: the archive of notes. */
    val Archive = stroke("M3 4h18v4H3zM5 8v11a1 1 0 0 0 1 1h12a1 1 0 0 0 1-1V8M10 12h4")
    val ArchiveSmall = stroke("M3 4h18v4H3zM5 8v11a1 1 0 0 0 1 1h12a1 1 0 0 0 1-1V8M10 12h4", 2.4f)
    /** Three dots: more actions, in a menu. */
    val More = stroke("M5 12h.01M12 12h.01M19 12h.01", 3.2f)
    val Pin = stroke("M12 17v5M8 3h8l-1 6 3 3v2H6v-2l3-3z")
    val PinSmall = stroke("M12 17v5M8 3h8l-1 6 3 3v2H6v-2l3-3z", 2.2f)
    val Edit = stroke("M4 20h4L19 9l-4-4L4 16zM14 6l4 4")
    val Stop = stroke("M7 5h10a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2z", 2.2f, filled = true)
    val Users = stroke("M12 8a3 3 0 1 1-6 0 3 3 0 0 1 6 0zM3 20c0-3 2.7-5 6-5s6 2 6 5M16 5.5a3 3 0 0 1 0 5M18 15c2 .6 3 2.3 3 5")
    /** Focus: a pallino in its ring; [FocusChosen], a bigger pallino, on the bottom bar when Focus is shown. */
    val Focus = strokeAndFill(circle(12f, 12f, 9f), circle(12f, 12f, 3f))
    val FocusChosen = strokeAndFill(circle(12f, 12f, 9f), circle(12f, 12f, 5.5f))
    /** A deadline: a target, with a pallino in the middle. */
    val Deadline = strokeAndFill(circle(12f, 12f, 9f) + circle(12f, 12f, 5f), circle(12f, 12f, 1.8f))
    val Snooze = stroke("M12 7v5l3 2M21 12a9 9 0 1 1-2.6-6.4M21 3v5h-5", 2.2f)
    val Skip = stroke("M6 6l8 6-8 6zM18 6v12", 2.2f)
    val Undo = stroke("M9 14L4 9l5-5M4 9h11a5 5 0 0 1 0 10h-3")
    val Folder = stroke("M3 7a2 2 0 0 1 2-2h4l2 2h8a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z")

    // the icons a project can have (ui/projects/ProjectIcons), besides the folder
    val Book = stroke("M4 19.5A2.5 2.5 0 0 1 6.5 17H20V3H6.5A2.5 2.5 0 0 0 4 5.5zM4 19.5A2.5 2.5 0 0 0 6.5 22H20v-5")
    val GraduationCap = stroke("M22 10L12 5 2 10l10 5zM6 12v5c3 2 9 2 12 0v-5M22 10v6")
    val Briefcase = stroke("M4 8h16a1 1 0 0 1 1 1v10a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1V9a1 1 0 0 1 1-1zM8 8V5a1 1 0 0 1 1-1h6a1 1 0 0 1 1 1v3M3 13h18")
    val CodeBrackets = stroke("M8 7l-5 5 5 5M16 7l5 5-5 5M14 4l-4 16")
    val Heart = stroke("M12 20s-7.5-4.6-9.2-9.3A4.8 4.8 0 0 1 12 7.2a4.8 4.8 0 0 1 9.2 3.5C19.5 15.4 12 20 12 20z")
    val Home = stroke("M3 11l9-7 9 7v9a1 1 0 0 1-1 1h-5v-6H9v6H4a1 1 0 0 1-1-1z")
    val Star = stroke("M12 3l2.8 5.7 6.2.9-4.5 4.4 1.1 6.2L12 17.3l-5.6 2.9 1.1-6.2L3 9.6l6.2-.9z")
    val Music = stroke("M9 18V5l11-2v13" + circle(6f, 18f, 3f) + circle(17f, 16f, 3f))
    val Camera = stroke("M5 7h2l2-3h6l2 3h2a2 2 0 0 1 2 2v9a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V9a2 2 0 0 1 2-2z" + circle(12f, 13f, 3.5f))
    val Plane = stroke("M21 3L10 14M21 3l-7 18-4-7-7-4z")
    val Dumbbell = stroke("M6 7v10M18 7v10M3 10v4M21 10v4M6 12h12")
    val Leaf = stroke("M5 21C5 12 10 5.5 20 4c-.5 10-6.5 16-15 17zM5 21l8-8")
    val Coin = stroke(circle(12f, 12f, 9f) + "M15 9.5c-.5-1-1.6-1.5-3-1.5-1.7 0-3 .8-3 2s1.3 1.7 3 2 3 .8 3 2-1.3 2-3 2c-1.4 0-2.5-.5-3-1.5M12 6.5V8M12 16v1.5")
    val Chart = stroke("M4 4v16h16M8 16v-4M12 16V8M16 16v-6")
    val Palette = strokeAndFill(
        "M12 3a9 9 0 1 0 0 18c1 0 1.5-.7 1.5-1.5 0-1.1-1-1.4-1-2.4 0-1 .8-2.1 2-2.1H17a4 4 0 0 0 4-4c0-4.4-4-8-9-8z",
        circle(7.5f, 11f, 1.3f) + circle(10.5f, 7f, 1.3f) + circle(15.5f, 7.5f, 1.3f),
    )
    val Gift = stroke("M4 11h16v10H4zM3 7h18v4H3zM12 7v14M12 7C11 4 7 3 7 5.5S10 7 12 7zM12 7c1-3 5-4 5-1.5S14 7 12 7z")
    val Globe = stroke(circle(12f, 12f, 9f) + "M3 12h18M12 3c2.4 2.5 3.5 5.5 3.5 9s-1.1 6.5-3.5 9c-2.4-2.5-3.5-5.5-3.5-9s1.1-6.5 3.5-9z")
    val Rocket = stroke("M5 15c-1.5 1.5-2 5-2 5s3.5-.5 5-2M9 15l-3-3c1-4 5-9 13-9 0 8-5 12-9 13z" + circle(15f, 9f, 1.5f))
    val Cart = stroke("M3 4h2l2.5 11h11L21 7H6.4" + circle(9f, 19.5f, 1.5f) + circle(17f, 19.5f, 1.5f))
    val Trophy = stroke("M8 4h8v6a4 4 0 0 1-8 0zM8 6H5v1a3 3 0 0 0 3 3M16 6h3v1a3 3 0 0 1-3 3M12 14v4M8 21h8M9 18h6")
    /** The side menu's button (Labs), and what it holds: every space, a space's Inbox, the settings. */
    val Menu = stroke("M4 6h16M4 12h16M4 18h16")
    val Layers = stroke("M12 3l9 5-9 5-9-5zM3 13l9 5 9-5")
    val Inbox = stroke("M3 13l3-8h12l3 8v5a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2zM3 13h5l1.5 3h5L16 13h5")
    val Settings = stroke(
        circle(12f, 12f, 3f) + "M19.4 15a1.6 1.6 0 0 0 .3 1.8l.1.1a2 2 0 1 1-2.8 2.8l-.1-.1a1.6 1.6 0 0 0-2.7 1.1V21a2 2 0 1 1-4 0v-.1" +
            "a1.6 1.6 0 0 0-2.7-1.1l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1a1.6 1.6 0 0 0-1.1-2.7H3a2 2 0 1 1 0-4h.1a1.6 1.6 0 0 0 1.1-2.7l-.1-.1" +
            "a2 2 0 1 1 2.8-2.8l.1.1a1.6 1.6 0 0 0 2.7-1.1V3a2 2 0 1 1 4 0v.1a1.6 1.6 0 0 0 2.7 1.1l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1" +
            "a1.6 1.6 0 0 0 1.1 2.7H21a2 2 0 1 1 0 4h-.1a1.6 1.6 0 0 0-1.5 1.3z",
        1.8f,
    )
    val Import = stroke("M4 13v6a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-6M8 11l4 4 4-4M12 15V3")
    val Export = stroke("M4 13v6a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-6M16 7l-4-4-4 4M12 3v12")
    /** Two notes joining into one: Merge. */
    val Merge = stroke("M6 3v3a6 6 0 0 0 6 6 6 6 0 0 0 6-6V3M12 12v9M8.5 17.5L12 21l3.5-3.5")
    val Link = stroke("M10 14a4 4 0 0 0 5.7 0l3-3a4 4 0 0 0-5.7-5.7l-1 1M14 10a4 4 0 0 0-5.7 0l-3 3a4 4 0 0 0 5.7 5.7l1-1")
    /** A picture: a frame, a hill and the sun. */
    val Picture = stroke("M5 4h14a1 1 0 0 1 1 1v14a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V5a1 1 0 0 1 1-1zM4 16l5-5 4 4 2-2 5 5M15.5 8.5h.01")
    /**
     * A tomato, the pomodoro on Focus: red with green leaves, shown with `tint = Color.Unspecified`; tinted, it is
     * one colour (low colour).
     */
    val Tomato: ImageVector =
        ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .addPath(pathData = addPathNodes("M12 7.3C7 7.3 3 10.4 3 14.3S7 21.3 12 21.3s9-3.1 9-7-4-7-9-7z"), fill = SolidColor(PomodoroColours.Focus))
            .addPath(
                pathData = addPathNodes("M12 7.8 7.4 7.7M12 7.8l4.6-.1M12 7.8l-2.9 2.6M12 7.8l2.9 2.6M12 7.8c0-1.7.5-3 1.7-4"),
                stroke = SolidColor(PomodoroColours.Break), strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
            )
            .build()
    val Minus = stroke("M5 12h14", 2.2f)
    val Play = stroke("M7.5 5.2v13.6a.8.8 0 0 0 1.2.7l10.6-6.8a.8.8 0 0 0 0-1.4L8.7 4.5a.8.8 0 0 0-1.2.7z", 1.6f, filled = true)
    val Pause = stroke("M8 5.5v13M16 5.5v13", 3.2f)
    /** The tomato in outline, one colour like the other icons: in low colour. */
    val TomatoOutline = stroke("M9.2 7.6C5.6 8.3 3 10.9 3 14.3c0 3.9 4 7 9 7s9-3.1 9-7c0-3.4-2.6-6-6.2-6.7M12 8.2 8 7.6M12 8.2l4-.6M12 8.2 9.6 11M12 8.2 14.4 11M12 8.2c0-1.8.5-3.1 1.7-4.2")
    val History = stroke("M21 12a9 9 0 1 1-18 0 9 9 0 0 1 18 0zM12 7v5l3 2")
    /** The text of a photo: the corners of a frame around three lines. */
    val PhotoText = stroke("M4 8V5a1 1 0 0 1 1-1h3M16 4h3a1 1 0 0 1 1 1v3M20 16v3a1 1 0 0 1-1 1h-3M8 20H5a1 1 0 0 1-1-1v-3M8 9h8M8 12h8M8 15h5")
}
