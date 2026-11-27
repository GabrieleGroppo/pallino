package com.gabriele.pallino.data.settings

/**
 * How much room the top of a screen takes, chosen in Profile: [Small] has smaller titles and closer chips, so more of
 * the tasks, the notes and a note's text is seen. [key] is how it is saved; one not known (from a newer version)
 * reads as [Standard].
 */
enum class UiSize(val key: String) {
    Standard("standard"),
    Small("small");

    companion object {
        fun read(key: String?): UiSize = entries.firstOrNull { it.key == key } ?: Standard
    }
}
