package me.pallino.logic

import me.pallino.data.ME
import me.pallino.logic.reminders.ReminderSchedule
import me.pallino.data.Space
import me.pallino.data.Task
import me.pallino.data.personKey

/**
 * Whether this phone speaks up for the task: it is yours, or nobody's (and then everyone's). Someone else's is theirs to
 * be reminded of.
 */
val Task.isYours: Boolean get() = ReminderSchedule.isRecipient(who)

/**
 * Who [who] (as written after "@") is in [space], without adding anyone: you for your [firstName], the person as
 * written there, the only person whose first name it is ("@anna" for "Anna Maria"), or the name as typed.
 */
fun personFor(space: Space, firstName: String, who: String): String {
    val name = who.trim()
    if (name.isEmpty() || name == ME) return name
    if (firstName.isNotBlank() && personKey(name) == personKey(firstName)) return ME
    val people = space.people.map { it.name }
    people.firstOrNull { personKey(it) == personKey(name) }?.let { return it }
    return people.filter { personKey(it.substringBefore(' ')) == personKey(name) }.singleOrNull() ?: name
}

/**
 * What to write after "@" for [name], one of [people]: the first name when no one else has it ("Anna Maria" →
 * "Anna"), or else the whole name without spaces ("AnnaMaria"); [personFor] finds them again from either.
 */
fun mentionOf(name: String, people: List<String>): String {
    val word = { s: String -> s.filter { it.isLetterOrDigit() || it == '_' } }
    val first = name.trim().substringBefore(' ')
    val shared = people.count { personKey(it.trim().substringBefore(' ')) == personKey(first) } > 1
    return word(if (shared || first.isEmpty()) name else first)
}

/**
 * Who an "@…" being typed may be, [part] being what follows "@" so far: you first ([ME], for "me", "io" or your
 * [firstName]), then the [people] whose name, or a word of it, starts with it. Each with what to write after "@" for
 * them ([mentionOf]).
 */
fun personSuggestions(part: String, people: List<String>, firstName: String): List<Pair<String, String>> {
    val key = personKey(part)
    val you = key.isEmpty() || "me".startsWith(key) || "io".startsWith(key) || (firstName.isNotBlank() && personKey(firstName).startsWith(key))
    val them = people.filter { name -> personKey(name).startsWith(key) || name.split(' ').any { personKey(it).startsWith(key) } }
    return listOfNotNull(if (you) ME to "me" else null) + them.map { it to mentionOf(it, people) }
}
