package me.pallino.logic.pool

import me.pallino.data.SpaceId
import me.pallino.data.Task
import me.pallino.data.settings.DayParts
import me.pallino.logic.TaskMark
import me.pallino.logic.TaskParse
import me.pallino.logic.projectKey
import java.time.LocalDateTime

/**
 * What is written in the pool's one line, read: the shared reading ([TaskParse]) where "#" calls up a project, as "&"
 * does. A task is in one project: another "#" after the first stays in the title, as it is written. Which of the user's
 * projects it is, and where the task goes, is up to [Pool]. Offsets are those of [text].
 */
class PoolLine(val text: String, private val now: LocalDateTime, private val dayParts: DayParts = DayParts()) {
    /** The "#word" that is the project, unless an "&word" is. */
    private val hash = HASH.find(text)?.takeIf { TaskParse(text.replace('#', NUMBER_SIGN), now = now, dayParts = dayParts).projectToken == null }
    private val reworded = plainWords(text)

    /** The text without its "#word", the same length: the shared reading takes it for a tag, and only in ASCII. */
    private val plain: String = (hash?.let { reworded.first.replaceRange(it.range, " ".repeat(it.range.count())) } ?: reworded.first)
        // "#12" is a number, and a second "#word" only words: they stay in the title
        .replace('#', NUMBER_SIGN)
    private val parse = TaskParse(plain, now = now, dayParts = dayParts)

    /** The project called up with "#" or "&". */
    val name: String? = hash?.groupValues?.get(1) ?: parse.projectToken

    /** The words left for the title, or "" when there is none: "#thesis" alone, or "tomorrow". */
    val title: String = parse.toTask(SpaceId("")).title.replace(NUMBER_SIGN, '#').let { if (it == UNTITLED && !text.contains(UNTITLED, true)) "" else it }

    /** All that is written but its project: a note's text. */
    val words: String = name?.let { Regex("(?<!\\S)[#&]" + Regex.escape(it) + "(?![\\p{L}\\p{N}_-])\\s*").replaceFirst(text, "") }.let { it ?: text }.trim()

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
        } + listOfNotNull(hash?.let { TaskMark.Tag to it.range })
    }

    /** The task written, in [space]: with no project yet. */
    fun task(space: SpaceId): Task = parse.toTask(space).copy(title = title, tags = emptyList())

    /** The text changed by [TaskParse]'s way of editing it, with the words of the days it doesn't know put back. */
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

    private fun again(text: String) = PoolLine(text, now, dayParts)

    /** What is written after each ";". */
    private val reminderWords: String? by lazy { marks.filter { it.first == TaskMark.Reminder }.joinToString(" ;") { (_, r) -> text.substring(r).trim().removePrefix(";") }.ifEmpty { null } }

    /**
     * The text changed by [edit], with its place, deadline and reminder after everything else: an hour added behind one of
     * them would be taken for its own. The last two given here change too.
     */
    fun put(
        deadline: Pair<String, String?>? = parse.deadlineWord?.let { it to parse.deadlineAt }, reminder: String? = reminderWords, edit: PoolLine.() -> String = { text },
    ): String {
        val place = parse.location
        val bare = again(again(edited { withReminder(null) }).edited { withDeadline(null) }).edited { withPlace(null) }
        var next = again(again(bare).edit())
        if (place != null) next = again(next.edited { withPlace(place) })
        if (deadline != null) next = again(next.edited { withDeadline(deadline.first, deadline.second) })
        return if (reminder != null) next.edited { withReminder(reminder) } else next.text
    }

    fun withRepeat(phrase: String?): String = edited { withRepeat(phrase) }
    fun withoutDuration(): String = edited { withDuration(null) }

    /** The text in the project "#[slug]", in place of the one it calls up; null for none. */
    fun inProject(slug: String?): String {
        val without = (if (hash != null) text.removeRange(hash.range) else if (name != null) edited { withProject(null) } else text).replace(Regex("\\s+"), " ").trim()
        return if (slug == null) without else "$without #$slug".trim()
    }

    /** The text with "#[slug]" in place of the "#" being typed at its end ([typing]), or added to it. */
    fun withName(slug: String): String {
        val before = if (typing == null) text.trimEnd() else text.substring(0, text.lastIndexOf('#')).trimEnd()
        return if (before.isEmpty()) "#$slug" else "$before #$slug"
    }

    /** What follows a "#" being typed at the end of the text ("Dinner #din" → "din", "#" → ""), or null; not a second one. */
    val typing: String? = TYPED_HASH.find(text)?.takeIf { parse.projectToken == null && (hash == null || hash.range.first == it.range.first) }?.groupValues?.get(1)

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

/** What makes two names after "#" the same project: "Charity dinner", "#charity-dinner" and "#CharityDinner". */
fun tagKey(name: String): String = projectKey(name).ifEmpty { name.trim().lowercase() }
