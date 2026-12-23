package me.pallino.logic.notes

import java.text.Normalizer

/*
 * "/" while a note is written: a list of the blocks a line can become, as on the web (slash.ts). It is at the start of
 * a line or after a space, and what follows it filters the list. Pure; the list is drawn by ui/notes/SlashMenu.kt.
 */

/**
 * A block "/" offers: [hint] is how it is written by hand, [names] the other names it is found by, in English and
 * Italian. [command] writes it.
 */
enum class SlashBlock(val label: String, val command: FormatCommand, val hint: String?, val names: String) {
    Text("Text", FormatCommand.Line(LineKind.Text), null, "paragraph plain testo paragrafo"),
    H1("Heading 1", FormatCommand.Line(LineKind.H1), "#", "h1 title titolo 1"),
    H2("Heading 2", FormatCommand.Line(LineKind.H2), "##", "h2 title titolo 2"),
    H3("Heading 3", FormatCommand.Line(LineKind.H3), "###", "h3 title titolo 3"),
    Todo("To-do list", FormatCommand.Line(LineKind.Todo), "- [ ]", "todo checkbox checklist elenco lista"),
    Bullet("Bulleted list", FormatCommand.Line(LineKind.Bullet), "-", "ul points elenco puntato lista"),
    Number("Numbered list", FormatCommand.Line(LineKind.Number), "1.", "ol elenco numerato lista"),
    Formula("Formula", FormatCommand.Block(FormatBlock.Formula), "$$", "math latex equation equazione matematica"),
    Code("Code block", FormatCommand.Block(FormatBlock.Code), "```", "codice"),
    Table("Table", FormatCommand.Block(FormatBlock.Table), null, "tabella"),
    Callout("Callout", FormatCommand.Block(FormatBlock.Callout), "> [!NOTE]", "note info box avviso riquadro"),
    Quote("Quote", FormatCommand.Line(LineKind.Quote), ">", "citazione"),
    Rule("Line", FormatCommand.Block(FormatBlock.Rule), "---", "divider rule separator linea divisore separatore"),
}

/** The "/" the cursor is after: from [start] of the text to the cursor, with [query] written after it. */
data class SlashTyped(val start: Int, val query: String)

private val slashRe = Regex("""(?:^|\s)/([\p{L}\p{N}-]*(?: [\p{L}\p{N}]+)?)$""")

/** The "/" the cursor at [at] of [text] is after, or null; in code and formulas "/" is only a character. */
fun slashAt(text: String, at: Int): SlashTyped? {
    val before = text.substring(text.lastIndexOf('\n', at - 1) + 1, at)
    if ('/' !in before) return null
    val query = slashRe.find(before)?.groupValues?.get(1) ?: return null
    return if (inPlainBlock(text, at)) null else SlashTyped(at - query.length - 1, query)
}

private val accents = Regex("""\p{M}+""")
private val joints = Regex("""[\s-]+""")
private fun plain(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).replace(accents, "").lowercase()

/** Whether [query] can be the start of [words], or of one of them. */
fun slashFinds(query: String, words: String): Boolean {
    val q = plain(query).trim()
    val w = plain(words)
    return " $q" in " $w" || w.replace(joints, "").startsWith(q.replace(joints, ""))
}

/** Those of [choices] that [query] finds: by their [label] first, then by their other [names]. */
fun <T> slashChoices(choices: List<T>, query: String, label: (T) -> String, names: (T) -> String): List<T> {
    if (query.isBlank()) return choices
    val (byLabel, others) = choices.partition { slashFinds(query, label(it)) }
    return byLabel + others.filter { slashFinds(query, names(it)) }
}

/** [text] with the "/" [typed] up to [at] gone and its line the block of [command]; one it is already it stays. */
fun slashDone(text: String, typed: SlashTyped, at: Int, command: FormatCommand): FormattedText {
    val without = text.removeRange(typed.start, at)
    val start = without.lastIndexOf('\n', typed.start - 1) + 1
    val end = without.indexOf('\n', typed.start).let { if (it < 0) without.length else it }
    if (command is FormatCommand.Line && lineKind(without.substring(start, end)) == command.kind) {
        return FormattedText(without, typed.start, typed.start)
    }
    return formatText(without, typed.start, typed.start, command)
}
