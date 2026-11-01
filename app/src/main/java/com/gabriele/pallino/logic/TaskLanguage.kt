package com.gabriele.pallino.logic

import com.gabriele.pallino.data.Reminder
import com.gabriele.pallino.data.ME
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.TaskId
import com.gabriele.pallino.data.capTags
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.TextStyle
import java.util.Locale

/**
 * Natural-language pick-up for the task field, in English or Italian:
 * "Call the notary tomorrow at 5pm by friday !!! #docs @luca &paperwork at the office",
 * "Chiamare il notaio domani alle 17 entro venerdì !!! #docs".
 * The deadline is by when, not when the task is done: it never gives the task its day or time. A time right after
 * it is the deadline's ("by fri 5pm", "entro venerdì alle 12"); a time alone is a deadline on the task's day, or
 * today ("tomorrow by 5pm", "entro le 17").
 * Priority is one to three exclamation marks on their own (!!! urgent, !! high, ! medium); &word is the
 * project, matched against the space's projects by [projectKey]; ";" starts a reminder (";tomorrow morning",
 * ";30m"), whose day and time are the reminder's, not the task's.
 */
class TaskParse(private val src: String, places: List<String> = emptyList(), now: LocalDateTime = LocalDateTime.now()) {
    private val today = now.toLocalDate()
    private val low = src.lowercase()
    private val repeatMatch = parseRecurrence(src)
    val recurrence = repeatMatch?.rule
    private val lowNoRepeat = repeatMatch?.let { low.replaceRange(it.range, " ".repeat(it.range.count())) } ?: low

    private val reminderMatches = Regex(REMINDER_RE).findAll(lowNoRepeat).toList()
    private val lowNoReminders = reminderMatches.fold(lowNoRepeat) { acc, m -> acc.replaceRange(m.range, " ".repeat(m.value.length)) }
    // groups: 1 the day, 2-5 a time after it, 6-9 a time alone (each: English, then the Italian hour, minutes, part of the day)
    private val deadlineMatch = Regex(
        "$WB(?:by|due|deadline|entro(?:\\s+(?:il|la|lo))?|scadenza)\\s+(?:($DW|\\d{1,2}/\\d{1,2})(?:\\s+(?:$DEADLINE_TIME))?|$DEADLINE_TIME)$WE",
    ).find(lowNoReminders)
    private val deadlineTime: String? = deadlineMatch?.groupValues?.let { g ->
        val t = if (g[1].isNotEmpty()) g.subList(2, 6) else g.subList(6, 10)
        when {
            t[0].isNotEmpty() -> t[0]
            t[1].isNotEmpty() -> italianTime(t[1].toInt(), t[2].toIntOrNull(), t[3].ifEmpty { null })
            else -> null
        }
    }
    private val lowNoDeadline = deadlineMatch?.let { lowNoReminders.replaceRange(it.range, " ".repeat(it.value.length)) } ?: lowNoReminders
    private val dateMatch = Regex("$WB($DW|\\d{1,2}/\\d{1,2})$WE").find(lowNoDeadline)
    private val enTime = Regex("\\b(\\d{1,2}(?::\\d{2})?\\s?(?:am|pm)|\\d{1,2}:\\d{2})\\b").find(lowNoDeadline)
    // "alle 17", "alle ore 17.30", "alle 5 di pomeriggio"
    private val itTime = Regex("$WB(?:alle(?:\\s+ore)?|ore)\\s+(\\d{1,2})(?:[:.](\\d{2}))?(?:\\s+(?:di|del|della)\\s+($IT_PART))?$WE").find(lowNoDeadline)
    private val itTimeValue = itTime?.let { m -> italianTime(m.groupValues[1].toInt(), m.groupValues[2].toIntOrNull(), m.groupValues[3].ifEmpty { null }) }
    /** The first time in the text, English or Italian. */
    private val italianFirst = itTimeValue != null && (enTime == null || itTime!!.range.first <= enTime.range.first)
    private val timeMatch = if (italianFirst) itTime else enTime
    private val prioMatch = Regex("(?<!\\S)(!{1,3})(?!\\S)").find(low)
    private val projectMatch = Regex(PROJECT_RE).find(src)
    private val tagMatches = Regex("#([\\w-]+)").findAll(src).toList()
    private val whoMatch = Regex("@([\\p{L}\\p{N}_]+)").find(src)
    // a known location wins, even with spaces ("at the main library"); otherwise one word after at/in
    private val knownLoc = places.filter { it.isNotBlank() }.sortedByDescending { it.length }.takeIf { it.isNotEmpty() }?.let { names ->
        Regex(
            // in Italian too: "a casa", "al campus", "all'università", "in biblioteca"
            "$WB(?:(?:at|in|a|al|alla|allo|presso)\\s+|all')(?:the\\s+)?(" + names.joinToString("|") { Regex.escape(it.trim()) } + ")(?![\\p{L}\\p{N}])",
            RegexOption.IGNORE_CASE,
        ).find(src)?.let { m -> m to names.first { it.trim().equals(m.groupValues[1], true) }.trim() }
    }
    private val locMatch = knownLoc?.first ?: Regex(
        "\\b(?:at|in)\\s+(?!\\d|today|tomorrow|tonight)(?:the\\s+)?([a-z][\\w'-]*)",
        RegexOption.IGNORE_CASE,
    ).find(src)

    val dateSet = dateMatch != null || timeMatch != null || recurrence != null
    val dateWord: String? = dateMatch?.groupValues?.get(1)
    val time: String? = if (italianFirst) itTimeValue else enTime?.groupValues?.get(1)
    private val repeatDayLabel = repeatMatch?.first(today)?.takeIf { it != today }
        ?.dayOfWeek?.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
    val dateVal: String = if (dateSet) listOfNotNull(dateWord?.let(::dateWordLabel) ?: repeatDayLabel ?: "Today", time).joinToString(" · ") else ""

    val prio: Int? = prioMatch?.groupValues?.get(1)?.let { 4 - it.length }
    val prioVal: String = prio?.let(::prioLabel) ?: ""

    /** The word after &, as typed; the store turns it into a project of the space. */
    val projectToken: String? = projectMatch?.groupValues?.get(1)

    /** The first #tags written, three at most ([capTags]); the others leave the title all the same. */
    val tags: List<String> = capTags(tagMatches.map { it.groupValues[1] }.filter { it.isNotEmpty() })
    val tagVal: String = if (tags.isEmpty()) "" else "#" + tags[0] + if (tags.size > 1) " +${tags.size - 1}" else ""

    val who: String? = whoMatch?.groupValues?.get(1)
    val whoVal: String = who?.let { "@" + it.cap() } ?: ""

    val deadlineSet = deadlineMatch != null
    /** The deadline's day as written, or null: no deadline, or one with a time alone. */
    val deadlineWord: String? = deadlineMatch?.groupValues?.get(1)?.ifEmpty { null }
    /** A time alone is on the task's day ("tomorrow by 5pm"), or today. */
    private val deadlineDayWord: String? = deadlineWord ?: dateWord.takeIf { deadlineSet }
    val deadlineVal: String = if (deadlineSet) listOfNotNull(deadlineDayWord?.cap() ?: "Today", deadlineTime).joinToString(" · ") else ""
    private val deadlineDay: LocalDate? = if (deadlineSet) today.plusDays((deadlineDayWord?.let { dayOffset(it, today) } ?: 0).toLong()) else null

    /** Reminders written with ";", in the order they were typed. */
    val reminders: List<Reminder> = reminderMatches.mapNotNull { parseReminder(it.groupValues[1], now) }

    val location: String? = locMatch?.groupValues?.get(1)
    /** A known location as it was saved ("Main library"), anything else capitalised. */
    val locVal: String = knownLoc?.second ?: location?.cap() ?: ""

    /** Feedback chips shown under the field, in the design's order. */
    val chips: List<String> = buildList {
        if (dateSet) add(dateVal)
        recurrence?.let { add(it.label) }
        if (deadlineSet) add("Deadline $deadlineVal")
        if (prio != null) add(prioVal)
        if (projectToken != null) add("&$projectToken")
        if (tags.isNotEmpty()) add(tagVal)
        if (who != null) add(whoVal)
        if (location != null) add(locVal)
        reminders.forEach { add("Remind " + reminderLabel(it, now.toLocalDate()).replaceFirstChar { c -> c.lowercase() }) }
    }

    /** A start date can have an introductory phrase when the task repeats. */
    private val dateRange: IntRange? = dateMatch?.let { m ->
        val before = if (repeatMatch == null) null else Regex("$WB(?:starting|from|a partire da|da)\\s+$").find(low.substring(0, m.range.first))
        (before?.range?.first ?: m.range.first)..m.range.last
    }

    /** The time token plus a preceding "at"; an Italian one has its "alle" already. */
    private val timeRange: IntRange? = if (italianFirst) itTime?.range else timeMatch?.let { m ->
        val before = Regex("\\bat\\s+$").find(low.substring(0, m.range.first))
        (before?.range?.first ?: m.range.first)..m.range.last
    }

    private fun without(ranges: List<IntRange?>): String {
        val chars = src.toCharArray()
        ranges.filterNotNull().forEach { r -> for (i in r) if (i in chars.indices) chars[i] = ' ' }
        return String(chars).replace(Regex("\\s+"), " ").trim()
    }

    private fun append(base: String, token: String?) = if (token == null) base else (if (base.isEmpty()) token else "$base $token")

    /** The text with the date word replaced (null removes it), for the Date menu. */
    fun withDate(word: String?): String = append(without(listOf(dateRange)), word)

    /** The text with the time replaced (null removes it). */
    fun withTime(t: String?): String = append(without(listOf(timeRange)), t?.let { "at $it" })

    /** The text with the date and time both removed. */
    fun withoutDate(): String = without(listOf(dateRange, timeRange))

    /** The text with the priority replaced (null removes it), for the Priority menu. */
    fun withPrio(p: Int?): String = append(without(listOf(prioMatch?.range)), p?.takeIf { it in 1..3 }?.let(::prioMarks))

    /** The text with the &project replaced (null removes it), for the Project menu. */
    fun withProject(slug: String?): String = append(without(listOf(projectMatch?.range)), slug?.let { "&$it" })

    /** The text with every recognised token removed, used as the saved task's title. */
    private val cleanTitle: String =
        without(
            listOf(repeatMatch?.range, deadlineMatch?.range, dateRange, timeRange, prioMatch?.range, whoMatch?.range, locMatch?.range, projectMatch?.range) +
                tagMatches.map { it.range } + reminderMatches.map { it.range },
        )
            .trimEnd(',', '.', ';').cap()

    fun toTask(space: SpaceId): Task = Task(
        id = TaskId(""),
        space = space,
        title = cleanTitle.ifBlank { "Untitled task" },
        // a time alone means today; nothing (a deadline alone too): no date
        day = dateWord?.let { today.plusDays(dayOffset(it, today).toLong()) } ?: repeatMatch?.first(today) ?: time?.let { today },
        time = time?.let(::formatTime) ?: "",
        deadline = deadlineDay,
        deadlineTime = deadlineTime?.let(::formatTime) ?: "",
        prio = prio ?: 4,
        tags = tags,
        // "@me" (or "@io") is you; another name stays as written, and the store finds the person (resolvePerson)
        who = when {
            who == null -> ""
            who.equals("me", true) || who.equals("io", true) -> ME
            else -> who.cap()
        },
        location = locVal,
        reminders = reminders,
        recurrence = recurrence,
    )

    companion object {
        const val DW = "today|tonight|tomorrow|next week|mon(?:day)?|tue(?:s(?:day)?)?|wed(?:nesday)?|thu(?:r(?:s(?:day)?)?)?|fri(?:day)?|sat(?:urday)?|sun(?:day)?" +
            "|oggi|stasera|stanotte|dopodomani|domani|(?:la\\s+)?prossima\\s+settimana|settimana\\s+prossima" +
            "|luned[iì]|marted[iì]|mercoled[iì]|gioved[iì]|venerd[iì]|sabato|domenica"

        /** Word edges that know accented letters ("venerdì"): \\b only knows a-z. */
        const val WB = "(?<![\\p{L}\\p{N}])"
        const val WE = "(?![\\p{L}\\p{N}])"
        const val IT_PART = "mattina|pomeriggio|sera|notte"

        /**
         * A deadline's time: "5pm", "at 17:30", or in Italian "alle 17", "le 17.30", "ore 5 di pomeriggio" (an hour
         * that exists, so "alle 25" isn't one). Four groups: the English time, the Italian hour, minutes and part.
         */
        const val DEADLINE_TIME = "(?:at\\s+)?(\\d{1,2}(?::\\d{2})?\\s?(?:am|pm)|\\d{1,2}:\\d{2})" +
            "|(?:alle|le|ore)(?:\\s+ore)?\\s+([01]?\\d|2[0-3])(?:[:.]([0-5]\\d))?(?:\\s+(?:di|del|della)\\s+($IT_PART))?"
        val PRIO_NAMES = mapOf(1 to "Urgent", 2 to "High", 3 to "Medium", 4 to "None")

        /** "&project": not inside a word ("R&D"), and not an HTML entity ("&amp;") from pasted or imported text. */
        const val PROJECT_RE = "(?<![\\p{L}\\p{N}&])&([\\p{L}\\p{N}][\\p{L}\\p{N}_-]*)(?![\\p{L}\\p{N}_-]*;)"
    }
}

/** 1 → "!!!", 2 → "!!", 3 → "!", 4 (none) → "". */
fun prioMarks(p: Int): String = if (p in 1..3) "!".repeat(4 - p) else ""

/** "!!! Urgent", or "No priority". */
fun prioLabel(p: Int): String = if (p in 1..3) "${prioMarks(p)} ${TaskParse.PRIO_NAMES[p]}" else "No priority"

/** "Charity dinner", "&charity-dinner" and "CharityDinner" are the same project. */
fun projectKey(name: String): String = name.lowercase().filter { it.isLetterOrDigit() }

/** "Charity dinner" → "Charity-dinner", to write after &. */
fun projectSlug(name: String): String = name.trim().replace(Regex("\\s+"), "-")

/** A project name from what was typed after &: "charity-dinner" → "Charity dinner". */
fun projectNameFrom(token: String): String = token.replace('-', ' ').replace('_', ' ').trim().cap()

/** A place being typed after "at" right before the cursor ("at the li" → "li"), or null. */
fun placeAtCursor(text: String, cursor: Int): String? =
    Regex("(?i)\\b(?:at|in)\\s+(?:the\\s+)?((?:[\\p{L}][\\p{L}\\p{N}' -]*)?)$").find(text.substring(0, cursor.coerceIn(0, text.length)))?.groupValues?.get(1)

/**
 * Whether the cursor is in the first words after a ";" (";fri at "): an "at" there is the reminder's time, so
 * no known locations are offered for it.
 */
fun inReminderAtCursor(text: String, cursor: Int): Boolean =
    Regex("(?<!\\S);\\S*(?:\\s+\\S+){0,2}\\s+(?:at\\s+\\S*)?$").containsMatchIn(text.substring(0, cursor.coerceIn(0, text.length)))

/** An & word being typed right before the cursor: what follows & so far, or null. */
fun projectTokenAtCursor(text: String, cursor: Int): String? =
    Regex("(?<![\\p{L}\\p{N}&])&([\\p{L}\\p{N}_-]*)$").find(text.substring(0, cursor.coerceIn(0, text.length)))?.groupValues?.get(1)

fun String.cap(): String = replaceFirstChar { it.uppercase() }

/** "tomorrow" → "Tomorrow", "3/11" → "Tue 3 Nov". */
fun dateWordLabel(word: String): String =
    if (Regex("\\d{1,2}/\\d{1,2}").matches(word)) dateLabel(LocalDate.now().plusDays(dayOffset(word).toLong())) else word.cap()

/** Days from [today] for a date word ("tomorrow", "fri", "3/11", "domani", "venerdì"). */
fun dayOffset(word: String, today: LocalDate = LocalDate.now()): Int {
    val w = word.lowercase().trim()
    when {
        w in setOf("today", "tonight", "oggi", "stasera", "stanotte") -> return 0
        w == "tomorrow" || w == "domani" -> return 1
        w == "dopodomani" -> return 2
        w == "next week" || w.endsWith("settimana") -> return 7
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
        "mon", "lun" -> DayOfWeek.MONDAY
        "tue", "mar" -> DayOfWeek.TUESDAY
        "wed", "mer" -> DayOfWeek.WEDNESDAY
        "thu", "gio" -> DayOfWeek.THURSDAY
        "fri", "ven" -> DayOfWeek.FRIDAY
        "sat", "sab" -> DayOfWeek.SATURDAY
        "sun", "dom" -> DayOfWeek.SUNDAY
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

/**
 * An Italian time, as "17:30": "alle 17.30", "alle 5 di pomeriggio". An hour from 1 to 6 with nothing after it is in
 * the afternoon ("alle 5" is 17:00: nobody plans a task at five in the morning); "di mattina" keeps the morning.
 */
fun italianTime(hour: Int, minute: Int?, part: String?): String? {
    if (hour > 23 || (minute ?: 0) > 59) return null
    val h = when {
        part == "mattina" -> hour
        part != null -> if (hour < 12) hour + 12 else hour
        hour in 1..6 -> hour + 12
        else -> hour
    }
    return "%d:%02d".format(h, minute ?: 0)
}
