package me.pallino.logic.pool

import java.text.Normalizer

private val ACCENTS = Regex("\\p{Mn}+")
private val NOT_WORD = Regex("[^\\p{L}\\p{N}]+")

/** [text] as it is looked for: no capitals, no accents. Letter for letter, so an index in it is one in [text]. */
fun folded(text: String): String = buildString(text.length) {
    text.forEach { c -> append(if (c.code < 128) c.lowercaseChar() else ACCENTS.replace(Normalizer.normalize(c.toString(), Normalizer.Form.NFD), "").firstOrNull()?.lowercaseChar() ?: c) }
}

/** The words of [text], [folded]. */
fun wordsOf(text: String): List<String> = folded(text).split(NOT_WORD).filter { it.isNotEmpty() }

/** Where in [text] the first of its words starting with [word] (folded) is, or null. */
fun placeOf(word: String, text: String): IntRange? {
    val t = folded(text)
    var at = t.indexOf(word)
    while (at >= 0) {
        if (at == 0 || !t[at - 1].isLetterOrDigit()) return at until at + word.length
        at = t.indexOf(word, at + 1)
    }
    return null
}
