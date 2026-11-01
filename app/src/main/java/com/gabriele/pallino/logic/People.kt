package com.gabriele.pallino.logic

import com.gabriele.pallino.data.ME
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.personKey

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
