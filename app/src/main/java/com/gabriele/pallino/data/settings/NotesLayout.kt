package com.gabriele.pallino.data.settings

/**
 * How Notes, its archive and the templates lay their notes out, chosen in Notes (⋯): [Grid], cards in two columns, or
 * [List], one note per row across the page. [key] is how it is saved; one not known (from a newer version), or none, reads
 * as [Default], the list.
 */
enum class NotesLayout(val key: String) {
    Grid("grid"),
    List("list");

    companion object {
        /** One note per row, unless the grid is chosen. */
        val Default = List

        fun read(key: String?): NotesLayout = entries.firstOrNull { it.key == key } ?: Default
    }
}
