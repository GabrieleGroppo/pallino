package com.gabriele.pallino.data.settings

/**
 * The typeface of notes (their title and text, in the editor, the preview and the cards), chosen in Profile. The rest
 * of the app keeps the phone's. [key] is how it is saved; one not known (from a newer version) reads as [Default].
 */
enum class NoteFont(val key: String) {
    System("system"),
    Inter("inter"),
    Atkinson("atkinson"),
    Literata("literata"),
    Quattro("quattro");

    companion object {
        val Default = Inter

        fun read(key: String?): NoteFont = entries.firstOrNull { it.key == key } ?: Default
    }
}
