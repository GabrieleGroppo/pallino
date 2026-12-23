package me.pallino.logic.pool

import me.pallino.data.SpaceId
import me.pallino.data.Task
import me.pallino.data.capTags
import me.pallino.data.settings.DayParts
import me.pallino.logic.TaskMark
import me.pallino.logic.TaskParse
import me.pallino.logic.projectKey
import java.time.LocalDateTime

/**
 * What is written in the pool's one line, read: Add's own reading ([TaskParse]) where "#" calls up a project, as "&"
 * does. The first word after "#" (or "&") is the project, the others are tags; which of the user's they are, and where
 * the task goes, is up to [Pool]. Offsets are those of [text].
 */
class PoolLine(val text: String, private val now: LocalDateTime, private val dayParts: DayParts = DayParts()) {
    private val hashes = HASH.findAll(text).toList()
    private val reworded = plainWords(text)

    /** The text without its "#words", the same length: the shared reading takes them for tags, and only in ASCII. */
    private val plain: String = hashes.fold(reworded.first) { t, m -> t.replaceRange(m.range, " ".repeat(m.range.count())) }
        // "#12" is a number, not a tag: it stays in the title
        .replace('#', NUMBER_SIGN)
    private val parse = TaskParse(plain, now = now, dayParts = dayParts)

    /** What is called up with "#" or "&", in order, each once: the first is where the task goes, the others its tags. */
    val names: List<String> = (listOfNotNull(parse.projectToken) + hashes.map { it.groupValues[1] }).distinctBy(::tagKey)

    /** The first of [names]. */
    val name: String? get() = names.firstOrNull()

    /** The words left for the title, or "" when there is none: "#thesis" alone, or "tomorrow". */
    val title: String = parse.toTask(SpaceId("")).title.replace(NUMBER_SIGN, '#').let { if (it == UNTITLED && !text.contains(UNTITLED, true)) "" else it }

    /** Who it is for, as written after "@"; null for nobody said. */
    val who: String? = parse.who
    val hasDay: Boolean get() = parse.dateSet
    val hasTime: Boolean get() = parse.time != null
    val hasPriority: Boolean get() = parse.prio != null
    val hasDuration: Boolean get() = parse.duration != null

    /** What is read, and where in [text]. */
    val marks: List<Pair<TaskMark, IntRange>> by lazy {
        parse.marks.map { (mark, range) ->
            // a day written in words covers all of them, not only the "5/1" it was read as
            mark to reworded.second.filter { it.range.first in range || range.first in it.range }
                .fold(range) { r, w -> minOf(r.first, w.range.first)..maxOf(r.last, w.range.last) }
        } + hashes.map { TaskMark.Tag to it.range }
    }

    /** The task written, in [space]: with no project yet, and the names after the first as its tags. */
    fun task(space: SpaceId): Task = parse.toTask(space).copy(title = title, tags = capTags(names.drop(1)))

    /** The text changed by Add's own way of editing it, with the words of the days it doesn't know put back. */
    private fun edited(edit: TaskParse.() -> String): String =
        reworded.second.fold(TaskParse(reworded.first, now = now, dayParts = dayParts).edit()) { t, r ->
            Regex("(?<!\\S)" + Regex.escape(r.short) + "(?!\\S)").replaceFirst(t, Regex.escapeReplacement(text.substring(r.range)))
        }

    /** The text for another day ([word]: "tomorrow", "sat"), or for none (null: its hour goes too). */
    fun withDay(word: String?): String = edited { if (word == null) withoutDate() else withDate(word) }
    fun withTime(time: String?): String = edited { withTime(time) }
    fun withPriority(priority: Int?): String = edited { withPrio(priority) }
    fun withPerson(mention: String?): String = edited { withPerson(mention) }
    fun withDuration(token: String): String = "${edited { withDuration(null) }} ~$token".trim()

    /** The text with "#[slug]" in place of the "#" being typed at its end ([typing]), or added to it. */
    fun withName(slug: String): String {
        val before = if (typing == null) text.trimEnd() else text.substring(0, text.lastIndexOf('#')).trimEnd()
        return if (before.isEmpty()) "#$slug" else "$before #$slug"
    }

    /** What follows a "#" being typed at the end of the text ("Dinner #din" → "din", "#" → ""), or null. */
    val typing: String? = TYPED_HASH.find(text)?.groupValues?.get(1)

    /** What follows an "@" being typed at the end of the text, or null. */
    val typingPerson: String? = TYPED_AT.find(text)?.groupValues?.get(1)

    companion object {
        private const val UNTITLED = "Untitled task"

        /** Stands in for a "#" that calls nothing up, which the shared reading would take out of the title. */
        private const val NUMBER_SIGN = '＃'

        /** "#thesis", "#caffè-bar", "#2027-trip": a letter at least, and not inside a word or an address. */
        private val HASH = Regex("(?<![\\p{L}\\p{N}#&/])#(?=[\\p{N}_-]*\\p{L})([\\p{L}\\p{N}][\\p{L}\\p{N}_-]*)")
        private val TYPED_HASH = Regex("(?<!\\S)#([\\p{L}\\p{N}_-]*)$")
        private val TYPED_AT = Regex("(?<!\\S)@([\\p{L}\\p{N}_]*)$")
    }
}

/** What makes two names after "#" the same one: "Charity dinner", "#charity-dinner" and "#CharityDinner". */
fun tagKey(name: String): String = projectKey(name).ifEmpty { name.trim().lowercase() }
