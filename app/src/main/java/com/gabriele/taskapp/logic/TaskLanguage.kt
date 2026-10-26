package com.gabriele.taskapp.logic

import com.gabriele.taskapp.data.Task
import java.time.DayOfWeek
import java.time.LocalDate

/**
 * Natural-language pick-up for the task field, ported from the design:
 * "Call the notary tomorrow at 5pm by friday p1 #docs @luca at the office".
 */
class TaskParse(src: String) {
    private val low = src.lowercase()

    private val deadlineMatch = Regex("\\b(?:by|due|deadline)\\s+($DW|\\d{1,2}/\\d{1,2})\\b").find(low)
    private val lowNoDeadline = deadlineMatch?.let { low.replaceRange(it.range, " ".repeat(it.value.length)) } ?: low
    private val dateMatch = Regex("\\b($DW)\\b").find(lowNoDeadline)
    private val timeMatch = Regex("\\b(\\d{1,2}(?::\\d{2})?\\s?(?:am|pm)|\\d{1,2}:\\d{2})\\b").find(lowNoDeadline)
    private val prioMatch = Regex("\\bp([1-4])\\b").find(low)
    private val tagMatches = Regex("#([\\w-]+)").findAll(src).toList()
    private val whoMatch = Regex("@(\\w+)").find(src)
    private val locMatch = Regex(
        "\\b(?:at|in)\\s+(?!\\d|today|tomorrow|tonight)(?:the\\s+)?([A-Za-z][\\w'-]*)",
        RegexOption.IGNORE_CASE,
    ).find(src)

    val dateSet = dateMatch != null || timeMatch != null
    val dateWord: String? = dateMatch?.groupValues?.get(1)
    val time: String? = timeMatch?.groupValues?.get(1)
    val dateVal: String = if (dateSet) listOfNotNull(dateWord?.cap() ?: "Today", time).joinToString(" · ") else ""

    val prio: Int? = prioMatch?.groupValues?.get(1)?.toInt()
    val prioVal: String = prio?.let { "P$it · ${PRIO_NAMES[it]}" } ?: ""

    val tags: List<String> = tagMatches.map { it.groupValues[1] }.filter { it.isNotEmpty() }
    val tagVal: String = if (tags.isEmpty()) "" else "#" + tags[0] + if (tags.size > 1) " +${tags.size - 1}" else ""

    val who: String? = whoMatch?.groupValues?.get(1)
    val whoVal: String = who?.let { "@" + it.cap() } ?: ""

    val deadlineWord: String? = deadlineMatch?.groupValues?.get(1)
    val deadlineVal: String = deadlineWord?.cap() ?: ""

    val location: String? = locMatch?.groupValues?.get(1)
    val locVal: String = location?.cap() ?: ""

    /** Feedback chips shown under the field, in the design's order. */
    val chips: List<String> = buildList {
        if (dateSet) add(dateVal)
        if (deadlineWord != null) add("Deadline $deadlineVal")
        if (prio != null) add(prioVal)
        if (tags.isNotEmpty()) add(tagVal)
        if (who != null) add(whoVal)
        if (location != null) add(locVal)
    }

    /** The text with every recognised token removed, used as the saved task's title. */
    private val cleanTitle: String = run {
        val ranges = buildList {
            deadlineMatch?.let { add(it.range) }
            dateMatch?.let { add(it.range) }
            timeMatch?.let { m ->
                // swallow a preceding "at" ("tomorrow at 5pm")
                val before = Regex("\\bat\\s+$").find(low.substring(0, m.range.first))
                add((before?.range?.first ?: m.range.first)..m.range.last)
            }
            prioMatch?.let { add(it.range) }
            tagMatches.forEach { add(it.range) }
            whoMatch?.let { add(it.range) }
            locMatch?.let { add(it.range) }
        }
        val chars = src.toCharArray()
        ranges.forEach { r -> for (i in r) if (i in chars.indices) chars[i] = ' ' }
        String(chars).replace(Regex("\\s+"), " ").trim().trimEnd(',', '.', ';').cap()
    }

    fun toTask(space: Int): Task = Task(
        id = 0,
        space = space,
        title = cleanTitle.ifBlank { "Untitled task" },
        // with only a deadline, the task shows up on its deadline day
        day = dateWord?.let(::dayOffset) ?: deadlineWord?.let(::dayOffset) ?: 0,
        time = time?.let(::formatTime) ?: "",
        deadline = deadlineWord?.let(::dayOffset),
        prio = prio ?: 4,
        tags = tags,
        who = when {
            who == null -> ""
            who.equals("me", true) || who.equals("gabriele", true) -> "G"
            else -> who.first().uppercase()
        },
        location = locVal,
    )

    companion object {
        const val DW = "today|tonight|tomorrow|next week|mon(?:day)?|tue(?:s(?:day)?)?|wed(?:nesday)?|thu(?:r(?:s(?:day)?)?)?|fri(?:day)?|sat(?:urday)?|sun(?:day)?"
        val PRIO_NAMES = mapOf(1 to "Urgent", 2 to "High", 3 to "Medium", 4 to "Low")
    }
}

fun String.cap(): String = replaceFirstChar { it.uppercase() }

/** Days from today for a date word ("tomorrow", "fri", "3/11"). */
fun dayOffset(word: String): Int {
    val today = LocalDate.now()
    val w = word.lowercase()
    when {
        w == "today" || w == "tonight" -> return 0
        w == "tomorrow" -> return 1
        w == "next week" -> return 7
    }
    Regex("(\\d{1,2})/(\\d{1,2})").matchEntire(w)?.let { m ->
        val d = m.groupValues[1].toInt()
        val mo = m.groupValues[2].toInt()
        return runCatching {
            var date = LocalDate.of(today.year, mo, d)
            if (date.isBefore(today)) date = date.plusYears(1)
            (date.toEpochDay() - today.toEpochDay()).toInt()
        }.getOrDefault(0)
    }
    val dow = when (w.take(3)) {
        "mon" -> DayOfWeek.MONDAY
        "tue" -> DayOfWeek.TUESDAY
        "wed" -> DayOfWeek.WEDNESDAY
        "thu" -> DayOfWeek.THURSDAY
        "fri" -> DayOfWeek.FRIDAY
        "sat" -> DayOfWeek.SATURDAY
        "sun" -> DayOfWeek.SUNDAY
        else -> return 0
    }
    return (dow.value - today.dayOfWeek.value + 7) % 7
}

/** "5pm" → "5:00 PM", "17:30" → "5:30 PM". */
fun formatTime(raw: String): String {
    val m = Regex("(\\d{1,2})(?::(\\d{2}))?\\s?(am|pm)?").matchEntire(raw.trim().lowercase()) ?: return raw
    var h = m.groupValues[1].toInt()
    val min = m.groupValues[2].ifEmpty { "00" }
    val suffix = m.groupValues[3].ifEmpty { if (h >= 12) "pm" else "am" }
    if (h > 12) h -= 12
    if (h == 0) h = 12
    return "$h:$min ${suffix.uppercase()}"
}
