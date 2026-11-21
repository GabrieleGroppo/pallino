package com.gabriele.pallino.logic.notes

/**
 * [text] with what isn't prose blanked out: code blocks, formulas, links (their words and address, or what they stand for), web addresses, `code` and escaped marks
 * ("\#"). Spaces take their place, so lines and positions stay where they are. A "#" or "&" in there is part of an
 * address, of code or of a link's words, not a #tag or an &project: what reads tags and projects reads this.
 */
fun proseOnly(text: String): String = MarkdownText.of(text).prose

internal fun proseOf(t: MarkdownText): String {
    val text = t.text
    val lines = t.lines
    val inFence = t.fenced
    // a code block's or a formula's lines (and fences) go whole, and so does what "[words][id]" opens
    val gone = BooleanArray(lines.size) { i -> inFence[i] || isLinkDefinition(lines[i]) }
    val outside = if (gone.none { it }) text
    else lines.mapIndexed { i, l -> if (gone[i]) " ".repeat(l.length) else l }.joinToString("\n")
    val ranges = opaqueRanges(outside, noteReferences(text))
    if (ranges.isEmpty()) return outside
    val out = StringBuilder(outside)
    ranges.forEach { r -> for (i in r) if (out[i] != '\n') out.setCharAt(i, ' ') }
    return out.toString()
}

/**
 * [text] with each match of [regex] in its prose ([proseOnly]) given by [transform], which gets the original words
 * matched: an address or a link the match stretches over stays as it was written.
 */
fun replaceInProse(text: String, regex: Regex, transform: (String) -> String): String {
    val prose = proseOnly(text)
    if (prose === text) return regex.replace(text) { transform(it.value) }
    val out = StringBuilder()
    var last = 0
    regex.findAll(prose).forEach { m ->
        out.append(text, last, m.range.first).append(transform(text.substring(m.range)))
        last = m.range.last + 1
    }
    return out.append(text, last, text.length).toString()
}
