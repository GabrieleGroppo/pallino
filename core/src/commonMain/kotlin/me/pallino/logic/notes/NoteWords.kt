package me.pallino.logic.notes

/** A note's words in one: its title on the first line, then its text. */
fun noteWords(title: String, body: String): String = "${title.replace('\n', ' ')}\n$body"

fun titleOf(words: String): String = words.substringBefore('\n')
fun bodyOf(words: String): String = words.substringAfter('\n', "")

/**
 * A note's words ([noteWords]) changed both here ([mine]) and on the account ([theirs]) since [base]: the texts joined
 * ([mergeText]), and the title of who changed it, this one's when both did.
 */
fun mergeNoteWords(base: String, mine: String, theirs: String): String = noteWords(
    titleOf(mine).takeIf { it != titleOf(base) } ?: titleOf(theirs),
    mergeText(bodyOf(base), bodyOf(mine), bodyOf(theirs)),
)
