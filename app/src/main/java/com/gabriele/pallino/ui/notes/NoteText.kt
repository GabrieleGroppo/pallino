package com.gabriele.pallino.ui.notes

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gabriele.pallino.ui.theme.Appearance
import com.gabriele.pallino.ui.theme.NoteFamily

/**
 * The type of a note, the same where it is written and where it is read, in the typeface chosen in Profile
 * ([NoteFamily]): the title above it, the text, and its headings, a step down from one another and from the title.
 * The colour is the page's: `copy(color = …)`.
 */
object NoteText {
    /** Smaller with the small size (Profile → Size), for more of the text. */
    val title: TextStyle get() = if (Appearance.compact) {
        TextStyle(fontFamily = NoteFamily, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, lineHeight = 27.sp, letterSpacing = (-0.2).sp)
    } else {
        TextStyle(fontFamily = NoteFamily, fontSize = 26.sp, fontWeight = FontWeight.SemiBold, lineHeight = 32.sp, letterSpacing = (-0.3).sp)
    }
    val body: TextStyle get() = TextStyle(fontFamily = NoteFamily, fontSize = 17.sp, lineHeight = 25.sp)

    /** The text where it is read (locked), a little more open between its lines than where it is written. */
    val reading: TextStyle get() = body.copy(lineHeight = 27.sp)

    /** "#": under the title, smaller than it. */
    val h1: TextStyle get() = TextStyle(fontFamily = NoteFamily, fontSize = 23.sp, fontWeight = FontWeight.Bold, lineHeight = 29.sp, letterSpacing = (-0.2).sp)
    val h2: TextStyle get() = TextStyle(fontFamily = NoteFamily, fontSize = 20.sp, fontWeight = FontWeight.Bold, lineHeight = 26.sp, letterSpacing = (-0.1).sp)
    val h3: TextStyle get() = TextStyle(fontFamily = NoteFamily, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, lineHeight = 24.sp)

    /** "####" to "######": the text's size, semibold; the page colour a little lighter tells them apart. */
    val h4: TextStyle get() = TextStyle(fontFamily = NoteFamily, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, lineHeight = 25.sp)

    /** The room above a heading: more for a bigger one, so a section starts where its heading is. */
    fun spaceAbove(depth: Int): Dp = when (depth) {
        1 -> 14.dp
        2 -> 10.dp
        3 -> 6.dp
        else -> 4.dp
    }
}
