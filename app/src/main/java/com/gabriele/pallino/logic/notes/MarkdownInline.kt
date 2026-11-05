package com.gabriele.pallino.logic.notes

/** A #tag: letters, digits, "_" and "-" after a "#" that doesn't follow a word, a "#", "&" or "/" ("C#", "a/#b"). */
internal const val TAG = "(?<![\\w#&/])#[\\p{L}\\p{N}_-]+"

/** *italic*: only around words, so "2*3*4" and "**" stay as they are. */
internal const val ITALIC = """(?<![\p{L}\p{N}*])\*(?![\s*])[^*\n]+(?<![\s*])\*(?![\p{L}\p{N}*])"""

/** _underline_: only around words, so snake_case stays as it is. */
internal const val UNDERLINE = """(?<![\p{L}\p{N}_])_(?![\s_])[^_\n]+(?<![\s_])_(?![\p{L}\p{N}_])"""

data class Seg(
    val text: String,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val highlight: Boolean = false,
    val tag: Boolean = false,
)

private val inlineRe = Regex("""\*\*[^*]+\*\*|==[^=]+==|$TAG|$ITALIC|$UNDERLINE""")

fun inlineSegments(s: String): List<Seg> {
    val out = mutableListOf<Seg>()
    var last = 0
    inlineRe.findAll(s).forEach { m ->
        if (m.range.first > last) out += Seg(s.substring(last, m.range.first))
        val v = m.value
        out += when {
            v.startsWith("**") -> Seg(v.substring(2, v.length - 2), bold = true)
            v.startsWith("==") -> Seg(v.substring(2, v.length - 2), highlight = true)
            v.startsWith("#") -> Seg(v, tag = true)
            v.startsWith("*") -> Seg(v.substring(1, v.length - 1), italic = true)
            else -> Seg(v.substring(1, v.length - 1), underline = true)
        }
        last = m.range.last + 1
    }
    if (last < s.length) out += Seg(s.substring(last))
    return out
}
