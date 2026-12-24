package me.pallino.logic.notes

// compiled once, not at every call
private val SPACES = Regex("\\s+")
private val EMAIL = Regex("""[\w.%+-]+@[\w-]+(?:\.[\w-]+)+""")
private val ESCAPED = Regex("""\\([!-/:-@\[-`{-~])""")


/** A #tag: letters, digits, "_" and "-" after a "#" that doesn't follow a word, a "#", "&" or "/" ("C#", "a/#b"). */
internal const val TAG = "(?<![\\w#&/])#[\\p{L}\\p{N}_-]+"

/** *italic*: only around words, so "2*3*4" and "**" stay as they are; "**bold**" can be inside it. */
private const val ITALIC = """(?<![\p{L}\p{N}*])\*(?!\s|\*(?!\*))[^*\n]*+(?:\*\*(?!\s)[^*\n]++(?<!\s)\*\*[^*\n]*+)*+(?<!\s)\*(?![\p{L}\p{N}*])"""

/** _italic_: only around words, so snake_case stays as it is. */
private const val ITALIC_UNDERSCORE = """(?<![\p{L}\p{N}_])_(?![\s_])[^_\n]+(?<![\s_])_(?![\p{L}\p{N}_])"""

/**
 * A piece of a line as it is shown: its [text] and its styles. [link] is the web address it opens ("https:",
 * "mailto:" or "tel:"); a link to anything else keeps its words and opens nothing.
 */
data class Seg(
    val text: String,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val tag: Boolean = false,
    val link: String? = null,
    /** `code`: shown as it is written, in a typewriter font. */
    val code: Boolean = false,
)

/**
 * What a note's text defines for its lines: the addresses of "[id]: https://…", for "[words][id]". [None] for a text
 * without any.
 */
data class References(val links: Map<String, String> = emptyMap()) {
    /** The inline pattern with this text's references in it: "[words][id]" only for an [id] it defines. */
    internal val regex: Regex by lazy {
        if (links.isEmpty()) return@lazy inlineRe
        val ids = links.keys.joinToString("|") { Regex.escape(it) }
        val extra = """!?\[$LINK_WORDS]\[(?i:$ids)]|!?\[(?i:$ids)](?:\[])?"""
        Regex("""$ESCAPE|$CODE|$LINK|$extra|$AUTOLINK|$BARE_URL|$BOLD_ITALIC|$BOLD|$BOLD_ITALIC_UNDERSCORE|$BOLD_UNDERSCORE|$TAG|$ITALIC|$ITALIC_UNDERSCORE""")
    }

    /** The address [id] stands for ("[docs]" and "[Docs]" are the same). */
    fun link(id: String): String? = links[referenceKey(id)]

    companion object {
        val None = References()
    }
}

/** How references are told apart: without case or the spaces at the ends, one space between words. */
fun referenceKey(id: String) = id.trim().lowercase().replace(SPACES, " ")

/**
 * A link's words: "\]" and brackets in pairs ("[a [b] c](…)"). That each "[" gives up at the next one is what keeps a
 * line of "[[[[[" from costing a walk to its end for each of them.
 */
private const val LINK_WORDS = """[^\[\]\\\n]*+(?:(?:\\.|\[[^\[\]\\\n]*+])[^\[\]\\\n]*+)*+"""

/**
 * [text](address "title"), and ![words](address) for a picture (shown as a link with its words for now). The address
 * can be <in angle brackets>, with spaces, as the bookmarks of earlier versions wrote it, or hold balanced brackets
 * (Wikipedia's "Foo_(bar)").
 */
private const val LINK = """!?\[($LINK_WORDS)]\(\s*(<[^<>\n]*>|(?:[^\s()\\]|\\.|\((?:[^\s()\\]|\\.)*\))*)(?:\s+(?:"(?:\\.|[^"\\\n])*"|'(?:\\.|[^'\\\n])*'))?\s*\)"""

/** <https://…> and <name@example.com>. */
private const val AUTOLINK = """<(?:(?:https?|mailto|tel):[^\s<>]+|[\w.%+-]+@[\w-]+(?:\.[\w-]+)+)>"""

/** A web address written as it is, from "https://" or "www.", not inside a word or an e-mail address. */
private const val BARE_URL = """(?<![\p{L}\p{N}@/._-])(?:https?://|www\.)[^\s<>"]+"""

/** A mark that stands for itself: "\*" is an asterisk, "\#tag" isn't a tag. */
private const val ESCAPE = """\\[!-/:-@\[-`{-~]"""

/** `code`, or ``code with a ` in it``. */
private const val CODE = """``(?:[^`\n]|`(?!`))+``|`[^`\n]+`"""

private const val BOLD_ITALIC = """\*\*\*(?![\s*])[^*\n]+(?<![\s*])\*\*\*"""
/** A "*" in **bold**, single or closing an *italic* right at the end of it ("**a *b***"). */
private const val STAR_IN_BOLD = """\*(?:(?!\*)|(?=\*\*(?!\*)))"""

/**
 * **bold**: no space inside its marks, so "2 ** 3 ** 4" stays as it is; *italic* can be inside it. "***a** b*" is an
 * italic with a bold in it, and so no bold.
 */
private const val BOLD = """\*\*(?!\*?\s|\*\*|\*[^*\n]+\*\*(?!\*))[^*\n]*+(?:$STAR_IN_BOLD[^*\n]*+)*+(?<!\s)\*\*"""
/** ___bold and italic___, around words like _italic_. */
private const val BOLD_ITALIC_UNDERSCORE = """(?<![\p{L}\p{N}_])___(?![\s_])[^_\n]+(?<![\s_])___(?![\p{L}\p{N}_])"""
/** __bold__, around words like _italic_. */
private const val BOLD_UNDERSCORE = """(?<![\p{L}\p{N}_])__(?![\s_])[^_\n]+(?<![\s_])__(?![\p{L}\p{N}_])"""
private val inlineRe = Regex(
    """$ESCAPE|$CODE|$LINK|$AUTOLINK|$BARE_URL|$BOLD_ITALIC|$BOLD|$BOLD_ITALIC_UNDERSCORE|$BOLD_UNDERSCORE|$TAG|$ITALIC|$ITALIC_UNDERSCORE""",
)
internal val linkRe = Regex(LINK)

/**
 * What a found piece is, for [proseOnly]: a link's words and address, code and an escaped mark aren't the
 * note's #tags or &project; a style's text is prose.
 */
internal enum class Inline { Link, Reference, Url, Code, Escape, Style }

/** A construct found in a line: where it is, what it is, its text, and how many marks open and close a style. */
internal class Piece(val range: IntRange, val kind: Inline, val value: String, val marks: Int = 0)

/**
 * Every construct [s] has, in order, with the [refs] of its note; for a bare web address, without the punctuation
 * that ends a sentence.
 */
internal fun inlinePieces(s: String, refs: References = References.None): List<Piece> = refs.regex.findAll(s).map { m ->
    val v = m.value
    when {
        v.startsWith("\\") -> Piece(m.range, Inline.Escape, v)
        v.startsWith("`") -> Piece(m.range, Inline.Code, v)
        (v.startsWith("[") || v.startsWith("![")) && !linkRe.matches(v) -> Piece(m.range, Inline.Reference, v)
        v.startsWith("[") || v.startsWith("![") -> Piece(m.range, Inline.Link, v)
        v.startsWith("<") -> Piece(m.range, Inline.Link, v)
        // the styles start with a mark ("*", "#", "_"), an address with a letter
        v.startsWith("http", ignoreCase = true) || v.startsWith("www.", ignoreCase = true) -> {
            val url = withoutTrailingPunctuation(v)
            Piece(m.range.first until m.range.first + url.length, Inline.Url, url)
        }
        v.startsWith("#") -> Piece(m.range, Inline.Style, v)
        // "***a* b**" opens with three marks and is a bold: what a style holds starts where both its ends agree
        v.startsWith("*") -> Piece(m.range, Inline.Style, v, minOf(v.takeWhile { it == '*' }.length, v.takeLastWhile { it == '*' }.length, 3))
        v.startsWith("___") -> Piece(m.range, Inline.Style, v, 3)
        v.startsWith("__") -> Piece(m.range, Inline.Style, v, 2)
        else -> Piece(m.range, Inline.Style, v, 1)
    }
}.toList()

/** Where [s] isn't prose (links, addresses, code, escaped marks), also inside a style: "**[a #b](…)**". */
internal fun opaqueRanges(s: String, refs: References = References.None, offset: Int = 0): List<IntRange> = inlinePieces(s, refs).flatMap { p ->
    when {
        p.kind != Inline.Style -> listOf(p.range.first + offset..p.range.last + offset)
        p.marks == 0 -> emptyList()
        else -> opaqueRanges(p.value.substring(p.marks, p.value.length - p.marks), refs, offset + p.range.first + p.marks)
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
        EMAIL.matches(t) -> "mailto:$t"
        else -> null
    }
}

/** "\]" in a link's words is "]". */
private fun unescape(s: String) = s.replace(ESCAPED, "$1")

/** Code's text: "` a `" is " a " without the space that keeps it off the backticks. */
private fun codeText(v: String): String {
    val ticks = if (v.startsWith("``")) 2 else 1
    val inner = v.substring(ticks, v.length - ticks)
    return if (inner.length > 2 && inner.startsWith(' ') && inner.endsWith(' ') && inner.isNotBlank()) inner.substring(1, inner.length - 1) else inner
}

/** "[words][id]", "[id][]" or "[id]": the words, and the id. */
private val referenceRe = Regex("""^!?\[($LINK_WORDS)](?:\[([^\]\n]*)])?$""")

/**
 * The pieces of a line as they are shown, with the [refs] of its note: "[words][id]" is a link when the note writes
 * "[id]: https://…".
 */
fun inlineSegments(s: String, refs: References = References.None): List<Seg> {
    // the pieces a style's text is made of, with the style on each: styles go inside one another
    fun styled(v: String, marks: Int, with: (Seg) -> Seg) = inlineSegments(v.substring(marks, v.length - marks), refs).map(with)
    val out = mutableListOf<Seg>()
    var last = 0
    inlinePieces(s, refs).forEach { p ->
        if (p.range.first > last) out += Seg(s.substring(last, p.range.first))
        val v = p.value
        out += when {
            p.kind == Inline.Escape -> listOf(Seg(v.substring(1)))
            p.kind == Inline.Code -> listOf(Seg(codeText(v), code = true))
            p.kind == Inline.Url -> listOf(Seg(v, link = webAddress(v)))
            // the pieces' pattern and these two must agree; if one day they don't, the piece stays text, not a crash
            p.kind == Inline.Reference -> referenceRe.matchEntire(v)?.let { m ->
                val words = unescape(m.groupValues[1])
                val id = m.groupValues[2].ifEmpty { m.groupValues[1] }
                inlineSegments(words.ifEmpty { "image" }, refs).map { it.copy(tag = false, link = refs.link(id)?.let(::webAddress)) }
            } ?: listOf(Seg(v))
            v.startsWith("<") -> listOf(Seg(v.removeSurrounding("<", ">"), link = webAddress(v)))
            p.kind == Inline.Link -> linkRe.matchEntire(v)?.let { m ->
                val words = unescape(m.groupValues[1])
                val address = webAddress(unescape(m.groupValues[2]))
                // the words keep their styles; inside a link a #word is only words
                inlineSegments(words.ifEmpty { if (v.startsWith("!")) "image" else m.groupValues[2].removeSurrounding("<", ">") }, refs)
                    .map { it.copy(tag = false, link = address) }
            } ?: listOf(Seg(v))
            v.startsWith("#") -> listOf(Seg(v, tag = true))
            v.startsWith("*") -> styled(v, p.marks) { it.copy(bold = it.bold || p.marks >= 2, italic = it.italic || p.marks != 2) }
            v.startsWith("___") -> styled(v, 3) { it.copy(bold = true, italic = true) }
            v.startsWith("__") -> styled(v, 2) { it.copy(bold = true) }
            else -> styled(v, 1) { it.copy(italic = true) }
        }
        last = p.range.last + 1
    }
    if (last < s.length) out += Seg(s.substring(last))
    return out
}

/** A line's words as they read, without Markdown marks: a link's words, a style's text, code as it is. */
fun inlinePlainText(s: String): String = inlineSegments(s).joinToString("") { it.text }
