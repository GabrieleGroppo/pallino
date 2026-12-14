package com.gabriele.pallino.data.settings

/**
 * The typeface of notes (their title and text, in the editor, the preview and the cards), chosen in Profile: [Theme],
 * the one of the [AppTheme], unless another is chosen. [key] is how it is saved; one not known (from a newer version)
 * reads as [Default], and so does none: who never chose one follows the theme.
 */
enum class NoteFont(val key: String) {
    Theme("theme"),
    System("system"),
    Inter("inter"),
    Atkinson("atkinson"),
    Literata("literata"),
    Quattro("quattro");

    companion object {
        val Default = Theme

        fun read(key: String?): NoteFont = entries.firstOrNull { it.key == key } ?: Default
    }
}
