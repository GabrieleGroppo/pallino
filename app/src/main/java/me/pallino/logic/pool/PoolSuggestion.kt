package me.pallino.logic.pool

import me.pallino.data.ME
import me.pallino.data.Space
import me.pallino.data.SpaceId
import me.pallino.data.personKey
import me.pallino.logic.mentionOf
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** Something to add to the line with a tap: what it says, and the [line] it makes. */
data class PoolSuggestion(val kind: Kind, val label: String, val line: String, /** The space of a project that is in one only: its colour. */ val space: SpaceId? = null) {
    enum class Kind { Tag, Person, Day, Time, Priority }
}

/**
 * What a tap can add to [line], so the signs are there to be used and don't have to be known: the projects it may be about,
 * the people of the space it goes to, a day, then an hour, then its priority.
 */
fun Pool.suggestionsFor(line: PoolLine, place: PoolPlace, target: Space?, today: LocalDate, picked: SpaceId? = null): List<PoolSuggestion> = buildList {
    val tags = tagsFor(line, place, picked)
    fun tag(t: PoolTag) = add(PoolSuggestion(PoolSuggestion.Kind.Tag, "#" + t.slug, line.withName(t.slug), t.spaces.singleOrNull()))
    if (line.typing != null) {
        tags.take(MAX_TYPED).forEach(::tag)
        return@buildList
    }
    val people = target?.people.orEmpty().map { it.name }.filter { it != ME }
    line.typingPerson?.let { typed ->
        val key = personKey(typed)
        (people.ifEmpty { spaces.flatMap { s -> s.people.map { it.name } } }).distinct()
            .filter { name -> name.split(' ').any { personKey(it).startsWith(key) } && personKey(name) != key }
            .forEach { add(PoolSuggestion(PoolSuggestion.Kind.Person, "@$it", line.withPersonTyped(mentionOf(it, people)))) }
        return@buildList
    }
    if (line.title.isEmpty() && line.name == null) return@buildList
    if (!line.hasDay) {
        fun day(label: String, word: String) = add(PoolSuggestion(PoolSuggestion.Kind.Day, label, line.withDay(word)))
        day("Today", "today")
        day("Tomorrow", "tomorrow")
        // the weekend, unless it is today or tomorrow already
        val saturday = today.with(TemporalAdjusters.nextOrSame(DayOfWeek.SATURDAY))
        if (saturday > today.plusDays(1)) day("Saturday", "saturday")
    } else if (!line.hasTime) {
        listOf("9:00", "13:00", "18:00", "21:00").forEach { add(PoolSuggestion(PoolSuggestion.Kind.Time, it, line.withTime(it).hourAlone())) }
    }
    tags.take(MAX_TAGS_OFFERED).forEach(::tag)
    if (line.who == null) people.take(MAX_PEOPLE_OFFERED).forEach { add(PoolSuggestion(PoolSuggestion.Kind.Person, "@$it", line.withPerson(mentionOf(it, people)))) }
    if (!line.hasPriority) add(PoolSuggestion(PoolSuggestion.Kind.Priority, "Important", line.withPriority(2)))
}

/** [this] with "@[mention]" in place of the "@" being typed at its end. */
private fun PoolLine.withPersonTyped(mention: String): String = text.substring(0, text.lastIndexOf('@')) + "@$mention"

/** "tomorrow at 18:00" → "tomorrow 18:00": the hour a tap writes, as short as it is read. */
internal fun String.hourAlone(): String = replace(AT_TIME, " $1")

private val AT_TIME = Regex(" at (\\d{1,2}:\\d{2})")
private const val MAX_TYPED = 8
private const val MAX_TAGS_OFFERED = 3
private const val MAX_PEOPLE_OFFERED = 3
