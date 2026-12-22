package me.pallino.logic.notes

import java.text.Normalizer

/*
 * "/" while a note is written: a list of the blocks a line can become, as in Notion and on the web (slash.ts). It is at
 * the start of a line or after a space, and what follows it filters the list. Pure; the list is drawn by
 * ui/notes/SlashMenu.kt.
 */

/** A choice of "/": its [label], how it is written by hand ([hint]), and the other [names] it is found by. */
interface SlashChoice {
    val label: String
    val hint: String?
    /** In English and Italian. */
    val names: String
}

/** The blocks of "/", in the order they are listed. */
enum class SlashBlock(override val label: String, override val hint: String?, override val names: String, val command: FormatCommand) : SlashChoice {
    Text("Text", null, "paragraph plain testo paragrafo", FormatCommand.Line(LineKind.Text)),
    Heading1("Heading 1", "#", "h1 title titolo 1", FormatCommand.Line(LineKind.H1)),
    Heading2("Heading 2", "##", "h2 title titolo 2", FormatCommand.Line(LineKind.H2)),
    Heading3("Heading 3", "###", "h3 title titolo 3", FormatCommand.Line(LineKind.H3)),
    Todo("To-do list", "- [ ]", "todo checkbox checklist elenco lista", FormatCommand.Line(LineKind.Todo)),
    Bullet("Bulleted list", "-", "ul points elenco puntato lista", FormatCommand.Line(LineKind.Bullet)),
    Number("Numbered list", "1.", "ol elenco numerato lista", FormatCommand.Line(LineKind.Number)),
    Formula("Formula", "$$", "math latex equation equazione matematica", FormatCommand.Block(FormatBlock.Formula)),
    Code("Code block", "```", "codice", FormatCommand.Block(FormatBlock.Code)),
    Table("Table", null, "tabella", FormatCommand.Block(FormatBlock.Table)),
    Callout("Callout", "> [!NOTE]", "note info box avviso riquadro", FormatCommand.Block(FormatBlock.Callout)),
    Quote("Quote", ">", "citazione", FormatCommand.Line(LineKind.Quote)),
    Rule("Line", "---", "divider rule separator linea divisore separatore", FormatCommand.Block(FormatBlock.Rule)),
}

/** The "/" the cursor is after: where it is on its line, and what is written after it. */
data class Slash(val start: Int, val query: String)

private val SLASH = Regex("""(?:^|\s)/([\p{L}\p{N}-]*(?: [\p{L}\p{N}]+)?)$""")

/** The "/" the cursor is after, for its line up to it ([before]); null when there is none. */
fun slashAt(before: String): Slash? {
    // what follows a "/" is a word or two: a long line isn't read whole at each key
    val from = maxOf(0, before.length - 80)
    val m = SLASH.find(before.substring(from)) ?: return null
    // the cut put the "/" at the start of the text read, not of the line
    if (from > 0 && m.range.first == 0 && m.value.startsWith('/')) return null
    val query = m.groupValues[1]
    return Slash(before.length - query.length - 1, query)
}

private val MARKS = Regex("\\p{M}")
private val JOINS = Regex("[\\s-]+")
private fun plain(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).replace(MARKS, "").lowercase()
private fun joined(s: String) = s.replace(JOINS, "")

/** Those of [choices] that [query] can be the start of, or of a word of: by their label first, then by other names. */
fun <T : SlashChoice> slashChoices(choices: List<T>, query: String): List<T> {
    val q = plain(query).trim()
    if (q.isEmpty()) return choices
    fun starts(words: String): Boolean {
        val w = plain(words)
        return " $q" in " $w" || joined(w).startsWith(joined(q))
    }
    val (byLabel, others) = choices.partition { starts(it.label) }
    return byLabel + others.filter { starts(it.names) }
}
