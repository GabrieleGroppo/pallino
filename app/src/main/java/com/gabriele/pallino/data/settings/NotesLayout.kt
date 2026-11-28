package com.gabriele.pallino.data.settings

/**
 * How Notes, its archive and the templates lay their notes out, chosen in Notes (⋯): [Grid], cards in two columns, or
 * [List], one note per row across the page. [key] is how it is saved; one not known (from a newer version) reads as
 * [Grid].
 */
enum class NotesLayout(val key: String) {
    Grid("grid"),
    List("list");

    companion object {
        fun read(key: String?): NotesLayout = entries.firstOrNull { it.key == key } ?: Grid
    }
}
