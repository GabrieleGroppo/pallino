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
    val strike: Boolean = false,
    /** `code`: shown as it is written, in a typewriter font. */
    val code: Boolean = false,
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

/** A mark that stands for itself: "\*" is an asterisk, "\#tag" isn't a tag. */
private const val ESCAPE = """\\[!-/:-@\[-`{-~]"""

/** `code`, or ``code with a ` in it``. */
private const val CODE = """``(?:[^`\n]|`(?!`))+``|`[^`\n]+`"""

private const val BOLD_ITALIC = """\*\*\*(?![\s*])[^*\n]+(?<![\s*])\*\*\*"""
private const val BOLD = """\*\*[^*]+\*\*"""
/** __bold__, around words like _underline_. */
private const val BOLD_UNDERSCORE = """(?<![\p{L}\p{N}_])__(?![\s_])[^_\n]+(?<![\s_])__(?![\p{L}\p{N}_])"""
private const val STRIKE = """~~(?![\s~])[^~\n]+(?<![\s~])~~"""
private const val HIGHLIGHT = """==[^=]+=="""

private val inlineRe = Regex(
    """$ESCAPE|$CODE|$LINK|$AUTOLINK|$BARE_URL|$BOLD_ITALIC|$BOLD|$BOLD_UNDERSCORE|$STRIKE|$HIGHLIGHT|$TAG|$ITALIC|$UNDERLINE""",
)
private val linkRe = Regex(LINK)

/**
 * What a found piece is, for [proseOnly]: a link's words and address, code and an escaped mark aren't the note's
 * #tags or &project; a style's text is prose.
 */
internal enum class Inline { Link, Url, Code, Escape, Style }

/** A construct found in a line: where it is, what it is, its text, and how many marks open and close a style. */
internal class Piece(val range: IntRange, val kind: Inline, val value: String, val marks: Int = 0)

/** Every construct [s] has, in order; for a bare web address, without the punctuation that ends a sentence. */
internal fun inlinePieces(s: String): List<Piece> = inlineRe.findAll(s).map { m ->
    val v = m.value
    when {
        v.startsWith("\\") -> Piece(m.range, Inline.Escape, v)
        v.startsWith("`") -> Piece(m.range, Inline.Code, v)
        v.startsWith("[") || v.startsWith("![") -> Piece(m.range, Inline.Link, v)
        v.startsWith("<") -> Piece(m.range, Inline.Link, v)
        // the styles start with a mark ("*", "=", "#", "_"), an address with a letter
        v.startsWith("http", ignoreCase = true) || v.startsWith("www.", ignoreCase = true) -> {
            val url = withoutTrailingPunctuation(v)
            Piece(m.range.first until m.range.first + url.length, Inline.Url, url)
        }
        v.startsWith("#") -> Piece(m.range, Inline.Style, v)
        v.startsWith("***") -> Piece(m.range, Inline.Style, v, 3)
        v.startsWith("**") || v.startsWith("__") || v.startsWith("~~") || v.startsWith("==") -> Piece(m.range, Inline.Style, v, 2)
        else -> Piece(m.range, Inline.Style, v, 1)
    }
}.toList()

/** Where [s] isn't prose (links, addresses, code, escaped marks), also inside a style: "**[a #b](…)**". */
internal fun opaqueRanges(s: String, offset: Int = 0): List<IntRange> = inlinePieces(s).flatMap { p ->
    when {
        p.kind != Inline.Style -> listOf(p.range.first + offset..p.range.last + offset)
        p.marks == 0 -> emptyList()
        else -> opaqueRanges(p.value.substring(p.marks, p.value.length - p.marks), offset + p.range.first + p.marks)
    }
}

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

/** Code's text: "` a `" is " a " without the space that keeps it off the backticks. */
private fun codeText(v: String): String {
    val ticks = if (v.startsWith("``")) 2 else 1
    val inner = v.substring(ticks, v.length - ticks)
    return if (inner.length > 2 && inner.startsWith(' ') && inner.endsWith(' ') && inner.isNotBlank()) inner.substring(1, inner.length - 1) else inner
}

/** The pieces a style's text is made of, with the style on each: styles go inside one another. */
private fun styled(v: String, marks: Int, with: (Seg) -> Seg) = inlineSegments(v.substring(marks, v.length - marks)).map(with)

fun inlineSegments(s: String): List<Seg> {
    val out = mutableListOf<Seg>()
    var last = 0
    inlinePieces(s).forEach { p ->
        if (p.range.first > last) out += Seg(s.substring(last, p.range.first))
        val v = p.value
        out += when {
            p.kind == Inline.Escape -> listOf(Seg(v.substring(1)))
            p.kind == Inline.Code -> listOf(Seg(codeText(v), code = true))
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
            v.startsWith("#") -> listOf(Seg(v, tag = true))
            v.startsWith("***") -> styled(v, 3) { it.copy(bold = true, italic = true) }
            v.startsWith("**") || v.startsWith("__") -> styled(v, 2) { it.copy(bold = true) }
            v.startsWith("~~") -> styled(v, 2) { it.copy(strike = true) }
            v.startsWith("==") -> styled(v, 2) { it.copy(highlight = true) }
            v.startsWith("*") -> styled(v, 1) { it.copy(italic = true) }
            else -> styled(v, 1) { it.copy(underline = true) }
        }
        last = p.range.last + 1
    }
    if (last < s.length) out += Seg(s.substring(last))
    return out
}

/** A line's words as they read, without Markdown marks: a link's words, a style's text, code as it is. */
fun inlinePlainText(s: String): String = inlineSegments(s).joinToString("") { it.text }
