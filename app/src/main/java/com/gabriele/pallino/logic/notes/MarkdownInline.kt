package com.gabriele.pallino.logic.notes

/** A #tag: letters, digits, "_" and "-" after a "#" that doesn't follow a word, a "#", "&" or "/" ("C#", "a/#b"). */
internal const val TAG = "(?<![\\w#&/])#[\\p{L}\\p{N}_-]+"

/** *italic*: only around words, so "2*3*4" and "**" stay as they are. */
internal const val ITALIC = """(?<![\p{L}\p{N}*])\*(?![\s*])[^*\n]+(?<![\s*])\*(?![\p{L}\p{N}*])"""

/** _underline_: only around words, so snake_case stays as it is. */
internal const val UNDERLINE = """(?<![\p{L}\p{N}_])_(?![\s_])[^_\n]+(?<![\s_])_(?![\p{L}\p{N}_])"""

/**
 * A piece of a line as it is shown: its [text] and its styles. [link] is the web address it opens ("https:",
 * "mailto:" or "tel:"); a link to anything else keeps its words and opens nothing.
 */
data class Seg(
    val text: String,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val highlight: Boolean = false,
    val tag: Boolean = false,
    val link: String? = null,
)

/**
 * [text](address "title"), and ![words](address) for a picture (shown as a link with its words for now). The address
 * can be <in angle brackets>, with spaces, as bookmarks write it, or hold balanced brackets (Wikipedia's "Foo_(bar)").
 */
private const val LINK = """!?\[((?:\\.|[^\]\\\n])*)]\(\s*(<[^<>\n]*>|(?:[^\s()\\]|\\.|\((?:[^\s()\\]|\\.)*\))*)(?:\s+(?:"(?:\\.|[^"\\\n])*"|'(?:\\.|[^'\\\n])*'))?\s*\)"""

/** <https://…> and <name@example.com>. */
private const val AUTOLINK = """<(?:(?:https?|mailto|tel):[^\s<>]+|[\w.%+-]+@[\w-]+(?:\.[\w-]+)+)>"""

/** A web address written as it is, from "https://" or "www.", not inside a word or an e-mail address. */
private const val BARE_URL = """(?<![\p{L}\p{N}@/._-])(?:https?://|www\.)[^\s<>"]+"""

private val inlineRe = Regex("""$LINK|$AUTOLINK|$BARE_URL|\*\*[^*]+\*\*|==[^=]+==|$TAG|$ITALIC|$UNDERLINE""")
private val linkRe = Regex(LINK)

/** What a found piece is, for [proseOnly]: a link's words and address aren't the note's #tags or &project. */
internal enum class Inline { Link, Url, Style }

/** A construct found in a line: where it is, what it is, and the part of it that stays text. */
internal class Piece(val range: IntRange, val kind: Inline, val value: String)

/** Every construct [s] has, in order; for a bare web address, without the punctuation that ends a sentence. */
internal fun inlinePieces(s: String): List<Piece> = inlineRe.findAll(s).map { m ->
    val v = m.value
    when {
        v.startsWith("[") || v.startsWith("![") -> Piece(m.range, Inline.Link, v)
        v.startsWith("<") -> Piece(m.range, Inline.Link, v)
        // the styles start with a mark ("*", "=", "#", "_"), an address with a letter
        v.startsWith("http", ignoreCase = true) || v.startsWith("www.", ignoreCase = true) -> {
            val url = withoutTrailingPunctuation(v)
            Piece(m.range.first until m.range.first + url.length, Inline.Url, url)
        }
        else -> Piece(m.range, Inline.Style, v)
    }
}.toList()

/**
 * The full stop, comma or bracket after an address belongs to the sentence ("see https://x.org."), but a bracket
 * opened in the address stays ("…/Foo_(bar)").
 */
internal fun withoutTrailingPunctuation(url: String): String {
    var u = url
    while (u.isNotEmpty()) {
        val c = u.last()
        u = when {
            c in ".,;:!?'\"*_~" -> u.dropLast(1)
            c == ')' && u.count { it == ')' } > u.count { it == '(' } -> u.dropLast(1)
            c == ']' && u.count { it == ']' } > u.count { it == '[' } -> u.dropLast(1)
            else -> return u
        }
    }
    return u
}

/** The address a link opens, or null when it isn't a web address, an e-mail or a phone number. */
fun webAddress(target: String): String? {
    val t = target.trim().removeSurrounding("<", ">").trim().replace(" ", "%20")
    if (t.isEmpty() || t.any { it.isWhitespace() || it in "<>\"" }) return null
    val scheme = t.substringBefore(':', "").lowercase()
    return when {
        scheme == "http" || scheme == "https" -> t.takeIf { it.length > scheme.length + 3 && it.substring(scheme.length).startsWith("://") }
        scheme == "mailto" || scheme == "tel" -> t.takeIf { it.length > scheme.length + 1 }
        t.startsWith("www.", ignoreCase = true) && t.length > 4 -> "https://$t"
        Regex("""[\w.%+-]+@[\w-]+(?:\.[\w-]+)+""").matches(t) -> "mailto:$t"
        else -> null
    }
}

/** "\]" in a link's words is "]". */
private fun unescape(s: String) = s.replace(Regex("""\\([!-/:-@\[-`{-~])"""), "$1")

fun inlineSegments(s: String): List<Seg> {
    val out = mutableListOf<Seg>()
    var last = 0
    inlinePieces(s).forEach { p ->
        if (p.range.first > last) out += Seg(s.substring(last, p.range.first))
        val v = p.value
        out += when {
            p.kind == Inline.Url -> listOf(Seg(v, link = webAddress(v)))
            v.startsWith("<") -> listOf(Seg(v.removeSurrounding("<", ">"), link = webAddress(v)))
            p.kind == Inline.Link -> {
                val m = linkRe.matchEntire(v)!!
                val words = unescape(m.groupValues[1])
                val address = webAddress(unescape(m.groupValues[2]))
                // the words keep their styles; inside a link a #word is only words
                inlineSegments(words.ifEmpty { if (v.startsWith("!")) "image" else m.groupValues[2].removeSurrounding("<", ">") })
                    .map { it.copy(tag = false, link = address) }
            }
            v.startsWith("**") -> listOf(Seg(v.substring(2, v.length - 2), bold = true))
            v.startsWith("==") -> listOf(Seg(v.substring(2, v.length - 2), highlight = true))
            v.startsWith("#") -> listOf(Seg(v, tag = true))
            v.startsWith("*") -> listOf(Seg(v.substring(1, v.length - 1), italic = true))
            else -> listOf(Seg(v.substring(1, v.length - 1), underline = true))
        }
        last = p.range.last + 1
    }
    if (last < s.length) out += Seg(s.substring(last))
    return out
}

/** A line's words as they read, without Markdown marks: a link's words, a style's text. */
fun inlinePlainText(s: String): String = inlineSegments(s).joinToString("") { it.text }
