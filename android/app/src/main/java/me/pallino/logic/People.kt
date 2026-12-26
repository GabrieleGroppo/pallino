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
