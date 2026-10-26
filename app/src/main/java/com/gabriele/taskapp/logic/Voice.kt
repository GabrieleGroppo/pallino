package com.gabriele.taskapp.logic

/**
 * What was said, as tasks, taken literally: one per sentence, and a new one after "then", "and then", "also",
 * "after that" (or "poi", "e poi", "inoltre", "dopo", in Italian). Each is then read like typed text ([TaskParse]).
 * The AI will do this better; until then a long sentence with "and" stays one task.
 */
fun spokenTasks(transcript: String): List<String> {
    val sentences = transcript.split(Regex("(?<=[.!?;])\\s+|\\n+"))
    val joins = Regex("(?i)\\s*,?\\s*\\b(?:and then|after that|then|also|e poi|poi|inoltre|dopo di che|dopodiché)\\b\\s*,?\\s*")
    return sentences
        .flatMap { it.split(joins) }
        .map { it.trim().trimEnd('.', '!', ';', ',').trim() }
        .filter { s -> s.count { it.isLetter() } >= 2 }
        .map { it.replaceFirstChar(Char::uppercase) }
}

/** What was heard, added to [text] that was already there: a space between, or nothing. */
fun appendSpoken(text: String, heard: String): String {
    val h = heard.trim()
    if (h.isEmpty()) return text
    val t = text.trimEnd()
    return if (t.isEmpty()) h else "$t $h"
}
