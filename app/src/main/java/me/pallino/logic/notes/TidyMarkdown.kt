package me.pallino.logic.notes

/*
 * What of the AI's answer to Tidy Markdown is taken, as on the web (tidyMarkdown.ts): it may only change how a note is
 * laid out (its marks, spaces and empty lines), so an answer whose words, formulas or code aren't the note's is refused,
 * whatever the model says it did. What it is asked is in data/ai/NoteTidyProtocol.kt.
 */

/** A line's bullet, number or box is layout; so are the marks and the spaces. */
private val START = Regex("""^[\s>]*(?:[•◦▪‣·*+-]\s*|\d{1,9}[.)]\s+)?""")
private val FORMULA = Regex("""\$\$[^$]+\$\$|\$[^$\n]+\$""")
private val FORMULA_SPACES = Regex("""[\s$]+""")
private val LAYOUT = Regex("""[\s*_#>~=|$\\`-]+""")

/** What [text] says, without its layout: two texts with the same are the same note laid out in two ways. */
private fun said(text: String): String {
    val lines = text.split('\n')
    val code = mutableListOf<String>()
    val rest = mutableListOf<String>()
    var at = 0
    for (f in fencesIn(lines)) {
        if (f.math) continue
        rest += lines.subList(at, f.open)
        // code is itself, its spaces too
        code += f.info + "\n" + lines.subList(f.open + 1, f.close).joinToString("\n")
        at = f.close + 1
    }
    rest += lines.subList(at, lines.size)
    val words = rest.joinToString("\n") { it.replace(START, "") }
    fun plain(s: String) = s.replace(LAYOUT, "").replace("[X]", "[x]")
    return buildString {
        var from = 0
        for (m in FORMULA.findAll(words)) {
            append(plain(words.substring(from, m.range.first))).append('\u0001')
            append(m.value.replace(FORMULA_SPACES, "")).append('\u0001')
            from = m.range.last + 1
        }
        append(plain(words.substring(from))).append('\u0002').append(code.joinToString("\u0002"))
    }
}

/** Whether [after] is [before] laid out another way: the same words, formulas and code, in the same order. */
fun sameNote(before: String, after: String): Boolean = said(before) == said(after)

private val LAST_BREAKS = Regex("\n+$")

/** [answer], the AI's layout of [text], as the note takes it; null when it doesn't say what the note says. */
fun tidiedNote(answer: String, text: String): String? {
    val next = answer.replace("\r\n", "\n").replace('\r', '\n').replace(LAST_BREAKS, "") + if (text.endsWith('\n')) "\n" else ""
    return next.takeIf { sameNote(text, it) }
}
