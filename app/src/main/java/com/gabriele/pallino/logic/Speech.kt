package com.gabriele.pallino.logic

import java.time.LocalDateTime

/*
 * Spoken keywords for what is typed as a symbol, in English and Italian, so a dictated task reads like a typed one:
 *   urgent / urgente → !!!, important / importante → !!, low priority / senza fretta / con calma → !
 *   remind me / ricordami → ";" (…tomorrow morning, …30 minutes before, …in 20 minutes)
 *   project / progetto X → &X, assign to / assegna a X → @X, hashtag / etichetta X → #X
 * Only for what is dictated: typed text keeps its words.
 */

private const val B = "(?<![\\p{L}\\p{N}])"
private const val E = "(?![\\p{L}\\p{N}])"
private val IC = setOf(RegexOption.IGNORE_CASE)

private val PRIORITIES = listOf(
    // "not urgent" before "urgent"
    "!" to "low priority|not urgent|no rush|bassa priorit[àa]|priorit[àa] bassa|non urgente|senza fretta|con calma",
    "!!!" to "urgent|urgente|top priority|massima priorit[àa]",
    "!!" to "important|importante|high priority|alta priorit[àa]|priorit[àa] alta",
)

/** "it's", "è molto"… before a priority word go with it. */
private const val BEFORE_PRIORITY = "(?:(?:it's|it is|is|è|e'|molto|very|really|super)\\s+)*"

private const val REMIND = "remind me|ricordamelo|ricordami|avvisami"
private const val UNIT = "minutes?|mins?|minuti|minuto|hours?|ore|ora|days?|giorni|giorno"

/** A dictated task with its spoken keywords turned into symbols; [projects] are the space's, to find names of more words. */
fun fromSpeech(text: String, projects: List<String> = emptyList(), now: LocalDateTime = LocalDateTime.now()): String {
    var t = text
    // priority: the first kind said wins
    var mark: String? = null
    for ((symbol, words) in PRIORITIES) {
        val re = Regex("$B$BEFORE_PRIORITY(?:$words)$E", IC)
        if (re.containsMatchIn(t)) {
            t = re.replace(t, " ")
            if (mark == null) mark = symbol
        }
    }
    // project: an existing one (maybe of several words), else the next word
    Regex("$B(?:(?:in|into|for|to|on|nel|al|per|per il)\\s+(?:the\\s+)?)?(?:project|progetto)\\s+(.+)", IC).find(t)?.let { m ->
        val rest = m.groupValues[1]
        val known = projects.sortedByDescending { it.length }.firstOrNull { p -> Regex("^${Regex.escape(p)}$E", IC).containsMatchIn(rest) }
        val name = known ?: Regex("^[\\p{L}\\p{N}_-]+").find(rest)?.value
        if (name != null) t = t.substring(0, m.range.first) + " &" + projectSlug(name) + " " + rest.substring(name.length)
    }
    t = Regex("$B(?:assign(?:ed)? to|assegna(?:to|ta|lo|la)? a)\\s+(\\p{L}+)$E", IC).replace(t) { " @" + it.groupValues[1] + " " }
    t = Regex("$B(?:hashtag|etichetta|tag)\\s+(\\p{L}[\\p{L}\\p{N}_-]*)$E", IC).replace(t) { " #" + it.groupValues[1] + " " }
    t = reminderFromSpeech(t, now)
    // "read the paper, not urgent": no comma left hanging
    if (mark != null) t = t.trim().trimEnd(',', ';').trim() + " " + mark
    return t.replace(Regex("\\s+"), " ").replace(Regex(" ([,.?])(?=\\s|$)"), "$1").trim().replaceFirstChar(Char::uppercase)
}

private fun reminderFromSpeech(text: String, now: LocalDateTime): String {
    // "remind me to call Luca": the task itself, nothing to turn into a reminder
    val asTask = Regex("$B(?:$REMIND)\\s+(?:to|of|di|che|da)$E\\s*", IC)
    if (asTask.containsMatchIn(text)) return asTask.replace(text, "").replaceFirstChar(Char::uppercase)
    val amount = "(\\d+)\\s*($UNIT)|(an hour|a day|half an hour|un['’]?\\s*ora|un giorno|il giorno|the day|mezz['’]?\\s*ora)"
    // "remind me 30 minutes before", "ricordamelo un'ora prima": counting back from the task
    Regex("$B(?:$REMIND)\\s+(?:$amount)\\s+(?:before|prima)$E", IC).find(text)?.let { m ->
        val minutes = minutesOf(m.groupValues[1], m.groupValues[2], m.groupValues[3]) ?: return text
        val token = when {
            minutes % (24 * 60) == 0 -> "${minutes / (24 * 60)}d"
            minutes % 60 == 0 -> "${minutes / 60}h"
            else -> "${minutes}m"
        }
        return text.replaceRange(m.range, ";$token")
    }
    // "remind me in 20 minutes", "ricordami tra un'ora": from now, as a time of the clock
    Regex("$B(?:$REMIND)\\s+(?:in|tra|fra)\\s+(?:$amount)$E", IC).find(text)?.let { m ->
        val minutes = minutesOf(m.groupValues[1], m.groupValues[2], m.groupValues[3]) ?: return text
        val at = now.plusMinutes(minutes.toLong())
        val day = if (at.toLocalDate() == now.toLocalDate()) "" else if (at.toLocalDate() == now.toLocalDate().plusDays(1)) "tomorrow " else return text
        return text.replaceRange(m.range, ";$day%d:%02d".format(at.hour, at.minute))
    }
    // "remind me tomorrow morning": what follows is the reminder
    return Regex("$B(?:$REMIND)$E\\s*", IC).replace(text) { ";" }.replace(Regex(";\\s*$"), "")
}

private fun minutesOf(number: String, unit: String, words: String): Int? {
    val w = words.lowercase().replace(Regex("\\s+"), " ")
    return when {
        w.isNotEmpty() -> when {
            w.startsWith("half") || w.startsWith("mezz") -> 30
            w.contains("ora") || w.contains("hour") -> 60
            else -> 24 * 60
        }
        else -> {
            val n = number.toIntOrNull() ?: return null
            val u = unit.lowercase()
            n * when {
                u.startsWith("min") -> 1
                u.startsWith("h") || u.startsWith("or") -> 60
                else -> 24 * 60
            }
        }
    }
}
