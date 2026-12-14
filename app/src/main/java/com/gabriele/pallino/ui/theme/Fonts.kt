package com.gabriele.pallino.ui.theme

import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.gabriele.pallino.R
import com.gabriele.pallino.data.settings.NoteFont

/** The weights notes use: text, medium marks, semibold titles, bold. */
private val weights = listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold)

/**
 * A variable font (one file a style, every weight in it), upright and italic. Choosing the weight of a font from the
 * resources is still marked experimental in Compose; the other way, a file for each weight, would weigh four times as much.
 */
@OptIn(ExperimentalTextApi::class)
private fun variable(upright: Int, italic: Int) = FontFamily(
    weights.flatMap { w ->
        val axis = FontVariation.Settings(FontVariation.weight(w.weight))
        listOf(
            Font(upright, w, FontStyle.Normal, variationSettings = axis),
            Font(italic, w, FontStyle.Italic, variationSettings = axis),
        )
    },
)

internal val InterFamily = variable(R.font.note_inter, R.font.note_inter_italic)
internal val LiterataFamily = variable(R.font.note_literata, R.font.note_literata_italic)
private val atkinson = variable(R.font.note_atkinson, R.font.note_atkinson_italic)
internal val QuattroFamily = FontFamily(
    Font(R.font.note_quattro_regular, FontWeight.Normal),
    Font(R.font.note_quattro_italic, FontWeight.Normal, FontStyle.Italic),
    Font(R.font.note_quattro_bold, FontWeight.Bold),
    Font(R.font.note_quattro_bold_italic, FontWeight.Bold, FontStyle.Italic),
)

/** The typeface for [NoteFont]; the licenses are in assets/licenses/fonts. */
val NoteFont.family: FontFamily
    get() = when (this) {
        NoteFont.Theme -> Appearance.appTheme.noteFamily
        NoteFont.System -> FontFamily.Default
        NoteFont.Inter -> InterFamily
        NoteFont.Atkinson -> atkinson
        NoteFont.Literata -> LiterataFamily
        NoteFont.Quattro -> QuattroFamily
    }

/** The name of [NoteFont] in Profile. */
val NoteFont.label: String
    get() = when (this) {
        NoteFont.Theme -> "Theme's"
        NoteFont.System -> "System"
        NoteFont.Inter -> "Inter"
        NoteFont.Atkinson -> "Atkinson Hyperlegible"
        NoteFont.Literata -> "Literata"
        NoteFont.Quattro -> "iA Writer Quattro"
    }

/** The typeface of notes, as chosen in Profile: their title and text, written and shown. */
val NoteFamily: FontFamily get() = Appearance.noteFont.family

/** Code, in a note or in a line of it: JetBrains Mono, whatever the notes' typeface. */
val CodeFamily: FontFamily = variable(R.font.code_jetbrains_mono, R.font.code_jetbrains_mono_italic)

/** Goes with [CodeFamily], whose ligatures would draw "<!--" as an arrow: code shows as it is written. */
const val CODE_AS_WRITTEN = "liga 0, calt 0"

/**
 * The app's own text (not notes), the theme's ([uiFamily]: Inter, or Quattro in Typewriter), whatever the notes'
 * typeface. [PallinoTheme] makes it the default, so a Text that names no family is in it.
 */
val UiFamily: FontFamily get() = Appearance.appTheme.uiFamily

/** The big titles of the overviews and of the welcome screen, the theme's ([displayFamily]: Literata, a warm serif, in Pallino). */
val DisplayFamily: FontFamily get() = Appearance.appTheme.displayFamily
