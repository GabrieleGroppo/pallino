package com.gabriele.pallino.logic.notes

/**
 * [text] with what isn't prose blanked out: links (their words and address), web addresses, `code` and escaped marks
 * ("\#"). Spaces take their place, so lines and positions stay where they are. A "#" or "&" in there is part of an
 * address, of code or of a link's words, not a #tag or an &project: what reads tags and projects reads this.
 */
fun proseOnly(text: String): String {
    val ranges = opaqueRanges(text)
    if (ranges.isEmpty()) return text
    val out = StringBuilder(text)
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
