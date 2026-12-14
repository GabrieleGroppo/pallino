package com.gabriele.pallino.logic

import com.gabriele.pallino.data.Reminder
import com.gabriele.pallino.data.ME
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.TaskId
import com.gabriele.pallino.data.capTags
import com.gabriele.pallino.data.settings.DayPart
import com.gabriele.pallino.data.settings.DayParts
import com.gabriele.pallino.logic.notes.TextEdit
import com.gabriele.pallino.logic.tasks.durationLabel
import com.gabriele.pallino.logic.tasks.durationToken
import com.gabriele.pallino.logic.tasks.findDuration
import java.time.Duration
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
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
 * A part of the day after the day ("tomorrow morning", "venerdì sera"; "this afternoon", "stamattina", "tonight" are
 * today's) gives the time of [dayParts], unless a time is written: then it says which half of the day it is in
 * ("domani sera alle 8" is 20:00). The same for a deadline ("by friday evening", "entro domani sera").
 * "~" says how long it takes ("~30m", "~1h30", "~2 ore": [findDuration]), never when.
 */
class TaskParse(
    private val src: String,
    places: List<String> = emptyList(),
    now: LocalDateTime = LocalDateTime.now(),
    private val dayParts: DayParts = DayParts(),
) {
    private val today = now.toLocalDate()
    private val durationFound = findDuration(src)
    /** How long it takes, written after "~" ("~1h30"); the other words don't see it ("~2 ore" is no time). */
    val duration: Duration? = durationFound?.first
    private val durationRange: IntRange? = durationFound?.second
    private val low = src.lowercase().let { l -> durationRange?.let { r -> l.replaceRange(r, " ".repeat(r.count())) } ?: l }
    private val repeatMatch = parseRecurrence(src)
    val recurrence = repeatMatch?.rule
    private val lowNoRepeat = repeatMatch?.let { low.replaceRange(it.range, " ".repeat(it.range.count())) } ?: low

    private val reminderMatches = REMINDER.findAll(lowNoRepeat).toList()
    private val lowNoReminders = reminderMatches.fold(lowNoRepeat) { acc, m -> acc.replaceRange(m.range, " ".repeat(m.value.length)) }
    private val deadlineMatch = DEADLINE.findAll(lowNoReminders).firstOrNull { dayWordExists(it.groupValues[1]) }
    private val deadlineTime: String? = deadlineMatch?.groupValues?.let { g ->
        val part = dayPartOf(g[2]) ?: dayPartOf(g[1])
        val t = if (g[1].isNotEmpty()) g.subList(3, 7) else g.subList(7, 11)
        when {
            t[0].isNotEmpty() -> inPart(t[0], part)
            t[1].isNotEmpty() -> italianTime(t[1].toInt(), t[2].toIntOrNull(), t[3].ifEmpty { null } ?: part?.let(::italianPart))
            else -> part?.let { hhmm(dayParts.at(it)) }
        }
    }
    private val lowNoDeadline = deadlineMatch?.let { lowNoReminders.replaceRange(it.range, " ".repeat(it.value.length)) } ?: lowNoReminders
    // a day that exists: "31/02" stays in the title, as "17:75" does
    private val dateMatch = DATE.findAll(lowNoDeadline).firstOrNull { dayWordExists(it.groupValues[1]) }
    /**
     * A part of the day right after the day or the repeat ("tomorrow morning", "ogni lunedì sera"), or with no day,
     * one of today ("this afternoon", "stamattina"). Group 1 is its word; 2 is "stamattina" or "stamani".
     */
    private val partMatch: MatchResult? = run {
        dateMatch?.let { PART_AFTER.matchAt(lowNoDeadline, it.range.last + 1) }
            ?: repeatMatch?.let { PART_AFTER.matchAt(lowNoDeadline, it.range.last + 1) }
            ?: if (dateMatch == null) PART_TODAY.find(lowNoDeadline) else null
    }
    /** The part of the day: its word ("tomorrow evening", "stamattina"), or the day's own ("tonight", "stasera"). */
    private val part: DayPart? = partMatch?.let { dayPartOf(it.groupValues[1]) ?: dayPartOf(it.groupValues.getOrNull(2)) }
        ?: dayPartOf(dateMatch?.groupValues?.get(1))
    private val enTime = ENGLISH_TIME.find(lowNoDeadline)
    private val itTime = ITALIAN_TIME.find(lowNoDeadline)
    private val itTimeValue = itTime?.let { m ->
        italianTime(m.groupValues[1].toInt(), m.groupValues[2].toIntOrNull(), m.groupValues[3].ifEmpty { null } ?: part?.let(::italianPart))
    }
    /** The first time in the text, English or Italian. */
    private val italianFirst = itTimeValue != null && (enTime == null || itTime!!.range.first <= enTime.range.first)
    private val timeMatch = if (italianFirst) itTime else enTime
    private val prioMatch = PRIORITY.find(low)
    private val projectMatch = PROJECT.find(src)
    private val tagMatches = TAG.findAll(src).toList()
    private val whoMatch = WHO.find(src)
    // a known location wins, even with spaces ("at the main library"); otherwise one word after at/in
    private val knownLoc = places.filter { it.isNotBlank() }.sortedByDescending { it.length }.takeIf { it.isNotEmpty() }?.let { names ->
        Regex(
            // in Italian too: "a casa", "al campus", "all'università", "in biblioteca"
            "$WB(?:(?:at|in|a|al|alla|allo|presso)\\s+|all')(?:the\\s+)?(" + names.joinToString("|") { Regex.escape(it.trim()) } + ")(?![\\p{L}\\p{N}])",
            RegexOption.IGNORE_CASE,
        ).find(src)?.let { m -> m to names.first { it.trim().equals(m.groupValues[1], true) }.trim() }
    }
    private val locMatch = knownLoc?.first ?: LOCATION.find(src)

    val dateSet = dateMatch != null || timeMatch != null || recurrence != null || partMatch != null
    val dateWord: String? = dateMatch?.groupValues?.get(1)
    /** The time written ("domani sera alle 8" is 20:00), or else the part of the day's. */
    val time: String? = (if (italianFirst) itTimeValue else enTime?.groupValues?.get(1)?.let { inPart(it, part) })
        ?: part?.let { hhmm(dayParts.at(it)) }
    private val repeatDayLabel = repeatMatch?.first(today)?.takeIf { it != today }
        ?.dayOfWeek?.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
    val dateVal: String = if (dateSet) listOfNotNull(dateWord?.let(::dateWordLabel) ?: repeatDayLabel ?: "Today", time).joinToString(" · ") else ""

    val prio: Int? = prioMatch?.groupValues?.get(1)?.let { 4 - it.length }
    val prioVal: String = prio?.let(::prioLabel) ?: ""

    /** The word after &, as typed; the store turns it into a project of the space. */
    val projectToken: String? = projectMatch?.groupValues?.get(1)

    /** The first #tags written, three at most ([capTags]); the others leave the title all the same. */
    val tags: List<String> = capTags(tagMatches.map { it.groupValues[1] }.filter { it.isNotEmpty() })
    /** Every #tag written, past the first three too: the ones a quick toggle can take out. */
    val tagsWritten: List<String> = tagMatches.map { it.groupValues[1] }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }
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
        duration?.let { add(durationLabel(it)) }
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
        val before = if (repeatMatch == null) null else STARTING.find(low.substring(0, m.range.first))
        (before?.range?.first ?: m.range.first)..m.range.last
    }

    /** The time token plus a preceding "at"; an Italian one has its "alle" already. */
    private val timeRange: IntRange? = if (italianFirst) itTime?.range else timeMatch?.let { m ->
        val before = AT_BEFORE.find(low.substring(0, m.range.first))
        (before?.range?.first ?: m.range.first)..m.range.last
    }

    /**
     * What is read in the text, and where: each stretch with what it is, without the spaces around it. Add colours
     * them as they are typed, as the guide's legend does; where two overlap, the later one shows.
     */
    val marks: List<Pair<TaskMark, IntRange>> by lazy {
        buildList {
            repeatMatch?.let { add(TaskMark.Repeat to it.range) }
            dateRange?.let { add(TaskMark.Day to it) }
            partMatch?.let { add(TaskMark.Time to it.range) }
            timeRange?.let { add(TaskMark.Time to it) }
            deadlineMatch?.let { add(TaskMark.Deadline to it.range) }
            reminderMatches.forEach { add(TaskMark.Reminder to it.range) }
            prioMatch?.let { add(TaskMark.Priority to it.range) }
            projectMatch?.let { add(TaskMark.Project to it.range) }
            tagMatches.forEach { add(TaskMark.Tag to it.range) }
            whoMatch?.let { add(TaskMark.Person to it.range) }
            locMatch?.let { add(TaskMark.Place to it.range) }
            durationRange?.let { add(TaskMark.Duration to it) }
        }.map { (mark, range) -> mark to range.trimmedIn(src) }.filter { (_, range) -> !range.isEmpty() }
    }

    private fun without(ranges: List<IntRange?>): String {
        val chars = src.toCharArray()
        ranges.filterNotNull().forEach { r -> for (i in r) if (i in chars.indices) chars[i] = ' ' }
        return String(chars).replace(SPACES, " ").trim()
    }

    private fun append(base: String, token: String?) = if (token == null) base else (if (base.isEmpty()) token else "$base $token")

    /** The word of the part of the day, without "this" ("morning", "mattina" for "stamattina"), or null. */
    private val partWord: String? = partMatch?.let { m -> m.groupValues[1].ifEmpty { "mattina" } }

    /** The text with the date word replaced (null removes it), for the Date menu; a part of the day goes with the new day. */
    fun withDate(word: String?): String =
        append(without(listOf(dateRange, partMatch?.range)), word?.let { listOfNotNull(it, partWord).joinToString(" ") })

    /** The text with the time replaced (null removes it); a part of the day, which gave a time, goes too. */
    fun withTime(t: String?): String = append(without(listOf(timeRange, partMatch?.range)), t?.let { "at $it" })

    /** The text with the date and time both removed. */
    fun withoutDate(): String = without(listOf(dateRange, timeRange, partMatch?.range))

    /** The text with the priority replaced (null removes it), for the Priority menu. */
    fun withPrio(p: Int?): String = append(without(listOf(prioMatch?.range)), p?.takeIf { it in 1..3 }?.let(::prioMarks))

    /** The text with the duration replaced (null removes it): "~1h30". */
    fun withDuration(d: Duration?): String = append(without(listOf(durationRange)), d?.let { "~" + durationToken(it) })

    /** The text with the &project replaced (null removes it), for the Project menu. */
    fun withProject(slug: String?): String = append(without(listOf(projectMatch?.range)), slug?.let { "&$it" })

    /** The deadline's time as it is read ("17:00", "5pm"), or null: none, or a deadline for the whole day. */
    val deadlineAt: String? get() = deadlineTime

    /**
     * The text with the deadline replaced (both null remove it): "by fri", "by tomorrow 17:00", or "by 17:00" for a
     * time alone (on the task's day, or today).
     */
    fun withDeadline(day: String?, time: String? = null): String =
        append(without(listOf(deadlineMatch?.range)), if (day == null && time == null) null else listOfNotNull("by", day, time).joinToString(" "))

    /** The text with its reminders replaced by one (";tomorrow morning", ";30m"; null removes them). */
    fun withReminder(token: String?): String = append(without(reminderMatches.map { it.range }), token?.let { ";$it" })

    /** The part of the day written right after the repeat ("every monday evening"), which goes with it. */
    private val repeatPart: MatchResult? = partMatch?.takeIf { repeatMatch != null && it.range.first == repeatMatch.range.last + 1 }

    /** The text with the repeat replaced (null removes it): "every week", "every weekday". */
    fun withRepeat(phrase: String?): String =
        append(without(listOf(repeatMatch?.range, repeatPart?.range)), phrase?.let { listOfNotNull(it, repeatPart?.let { partWord }).joinToString(" ") })

    /** The text with #[tag] at the end, unless it is written already. */
    fun withTag(tag: String): String = append(without(emptyList()), "#$tag".takeIf { tagMatches.none { m -> m.groupValues[1].equals(tag, true) } })

    /** The text without #[tag]. */
    fun withoutTag(tag: String): String = without(tagMatches.filter { it.groupValues[1].equals(tag, true) }.map { it.range })

    /** The text with "@[mention]" as who it is for (null removes it): see [mentionOf]. */
    fun withPerson(mention: String?): String = append(without(listOf(whoMatch?.range)), mention?.let { "@$it" })

    /** The text with "at [place]" as where (null removes it). */
    fun withPlace(place: String?): String = append(without(listOf(locMatch?.range)), place?.trim()?.ifEmpty { null }?.let { "at $it" })

    /** The text with every recognised token removed, used as the saved task's title. */
    private val cleanTitle: String =
        without(
            listOf(
                repeatMatch?.range, deadlineMatch?.range, dateRange, partMatch?.range, timeRange, prioMatch?.range, whoMatch?.range,
                locMatch?.range, projectMatch?.range, durationRange,
            ) +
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
        duration = duration,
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
        private const val WEEKDAY_EN = "mon(?:day)?|tue(?:s(?:day)?)?|wed(?:nesday)?|thu(?:r(?:s(?:day)?)?)?|fri(?:day)?|sat(?:urday)?|sun(?:day)?"
        private const val WEEKDAY_IT = "luned[iì]|marted[iì]|mercoled[iì]|gioved[iì]|venerd[iì]|sabato|domenica"

        /**
         * The words of a day. "next monday", "lunedì prossimo" and "il prossimo lunedì" come before the weekday alone,
         * so the whole of them is the day: never today, the one after it ([dayOffset]).
         */
        const val DW = "today|tonight|tomorrow|next week|next\\s+(?:$WEEKDAY_EN)" +
            "|(?:il\\s+|la\\s+)?prossim[oa]\\s+(?:$WEEKDAY_IT)|(?:$WEEKDAY_IT)\\s+prossim[oa]" +
            "|$WEEKDAY_EN|oggi|stasera|stanotte|dopodomani|domani|(?:la\\s+)?prossima\\s+settimana|settimana\\s+prossima" +
            "|$WEEKDAY_IT"

        /** Word edges that know accented letters ("venerdì"): \\b only knows a-z. */
        const val WB = "(?<![\\p{L}\\p{N}])"
        const val WE = "(?![\\p{L}\\p{N}])"
        const val IT_PART = "mattina|pomeriggio|sera|notte"
        /** The parts of the day with a time in [DayParts], after a day: "tomorrow morning", "domani sera". */
        const val PARTS = "morning|afternoon|evening|mattina|pomeriggio|sera"

        /** Only an hour and minutes that exist: "17:75" and "25:00" stay text, as for [italianTime] and [parseReminder]. */
        private const val HOUR = "(?:[01]?\\d|2[0-3])"
        private const val MINUTES = "[0-5]\\d"
        /** A time in English: "5pm", "5:30 pm", "17:30". */
        private const val EN_TIME = "$HOUR(?::$MINUTES)?\\s?(?:am|pm)|$HOUR:$MINUTES"

        /**
         * A deadline's time: "5pm", "at 17:30", or in Italian "alle 17", "le 17.30", "ore 5 di pomeriggio" (an hour
         * that exists, so "alle 25" isn't one). Four groups: the English time, the Italian hour, minutes and part.
         */
        const val DEADLINE_TIME = "(?:at\\s+)?($EN_TIME)" +
            "|(?:alle|le|ore)(?:\\s+ore)?\\s+([01]?\\d|2[0-3])(?:[:.]([0-5]\\d))?(?:\\s+(?:di|del|della)\\s+($IT_PART))?"
        val PRIO_NAMES = mapOf(1 to "Urgent", 2 to "High", 3 to "Medium", 4 to "None")

        /** "&project": not inside a word ("R&D"), and not an HTML entity ("&amp;") from pasted or imported text. */
        const val PROJECT_RE = "(?<![\\p{L}\\p{N}&])&([\\p{L}\\p{N}][\\p{L}\\p{N}_-]*)(?![\\p{L}\\p{N}_-]*;)"

        // compiled once: a TaskParse is made at every key typed on Add
        private val REMINDER = Regex(REMINDER_RE)
        // groups: 1 the day, 2 a part of the day after it, 3-6 a time after them, 7-10 a time alone (each: English, then
        // the Italian hour, minutes, part of the day)
        private val DEADLINE = Regex(
            "$WB(?:by|due|deadline|entro(?:\\s+(?:il|la|lo))?|scadenza)\\s+" +
                "(?:($DW|\\d{1,2}/\\d{1,2})(?:\\s+($PARTS))?(?:\\s+(?:$DEADLINE_TIME))?|$DEADLINE_TIME)$WE",
        )
        private val DATE = Regex("$WB($DW|\\d{1,2}/\\d{1,2})$WE")
        private val PART_AFTER = Regex("\\s+($PARTS)$WE")
        private val PART_TODAY = Regex("$WB(?:(?:this|questa|questo)\\s+($PARTS)|(stamattina|stamani))$WE")
        // not after ":", or the end of a time that doesn't exist would be one: "00 pm" of "25:00 pm"
        private val ENGLISH_TIME = Regex("\\b(?<!:)($EN_TIME)\\b")
        // "alle 17", "alle ore 17.30", "alle 5 di pomeriggio"
        private val ITALIAN_TIME = Regex("$WB(?:alle(?:\\s+ore)?|ore)\\s+(\\d{1,2})(?:[:.](\\d{2}))?(?:\\s+(?:di|del|della)\\s+($IT_PART))?$WE")
        private val PRIORITY = Regex("(?<!\\S)(!{1,3})(?!\\S)")
        private val PROJECT = Regex(PROJECT_RE)
        private val TAG = Regex("#([\\w-]+)")
        // "@" with nothing before it: "a@b.com" is an address, not a person
        private val WHO = Regex("(?<!\\S)@([\\p{L}\\p{N}_]+)")
        private val LOCATION = Regex("\\b(?:at|in)\\s+(?!\\d|today|tomorrow|tonight)(?:the\\s+)?([a-z][\\w'-]*)", RegexOption.IGNORE_CASE)
        private val STARTING = Regex("$WB(?:starting|from|a partire da|da)\\s+$")
        private val AT_BEFORE = Regex("\\bat\\s+$")
        private val SPACES = Regex("\\s+")
    }
}

/** "morning", "mattina", "stamattina" → Morning; "afternoon", "pomeriggio" → Afternoon; "evening", "sera", "tonight", "stasera" → Evening. */
fun dayPartOf(word: String?): DayPart? = when (word?.lowercase()) {
    "morning", "mattina", "stamattina", "stamani" -> DayPart.Morning
    "afternoon", "pomeriggio" -> DayPart.Afternoon
    "evening", "sera", "tonight", "stasera" -> DayPart.Evening
    else -> null
}

/** The part as [italianTime] knows it. */
private fun italianPart(part: DayPart): String = when (part) {
    DayPart.Morning -> "mattina"
    DayPart.Afternoon -> "pomeriggio"
    DayPart.Evening -> "sera"
}

/** "8:30" in the afternoon or evening is 20:30; "8pm", "20:30" and a morning's times stay as written. */
private fun inPart(raw: String, part: DayPart?): String {
    if (part == null || part == DayPart.Morning) return raw
    val m = HOUR_MINUTES.matchEntire(raw) ?: return raw
    val h = m.groupValues[1].toInt()
    return if (h in 1..11) "${h + 12}:${m.groupValues[2]}" else raw
}

/** "21:00", as [formatTime] reads it. */
private fun hhmm(t: LocalTime): String = "%d:%02d".format(t.hour, t.minute)

/** 1 → "!!!", 2 → "!!", 3 → "!", 4 (none) → "". */
fun prioMarks(p: Int): String = if (p in 1..3) "!".repeat(4 - p) else ""

/** "!!! Urgent", or "No priority". */
fun prioLabel(p: Int): String = if (p in 1..3) "${prioMarks(p)} ${TaskParse.PRIO_NAMES[p]}" else "No priority"

/** "Charity dinner", "&charity-dinner" and "CharityDinner" are the same project. */
fun projectKey(name: String): String = name.lowercase().filter { it.isLetterOrDigit() }

/** "Charity dinner" → "Charity-dinner", to write after &. */
fun projectSlug(name: String): String = name.trim().replace(SPACES, "-")

/** A project name from what was typed after &: "charity-dinner" → "Charity dinner". */
fun projectNameFrom(token: String): String = token.replace('-', ' ').replace('_', ' ').trim().cap()

/** A place being typed after "at" right before the cursor ("at the li" → "li"), or null. */
fun placeAtCursor(text: String, cursor: Int): String? =
    PLACE_AT_CURSOR.find(text.substring(0, cursor.coerceIn(0, text.length)))?.groupValues?.get(1)

/**
 * Whether the cursor is in the first words after a ";" (";fri at "): an "at" there is the reminder's time, so
 * no known locations are offered for it.
 */
fun inReminderAtCursor(text: String, cursor: Int): Boolean =
    REMINDER_AT_CURSOR.containsMatchIn(text.substring(0, cursor.coerceIn(0, text.length)))

/** An & word being typed right before the cursor: what follows & so far, or null. */
fun projectTokenAtCursor(text: String, cursor: Int): String? =
    PROJECT_AT_CURSOR.find(text.substring(0, cursor.coerceIn(0, text.length)))?.groupValues?.get(1)

/** An @ word being typed right before the cursor: what follows @ so far (who the task is for), or null. */
fun personTokenAtCursor(text: String, cursor: Int): String? =
    PERSON_AT_CURSOR.find(text.substring(0, cursor.coerceIn(0, text.length)))?.groupValues?.get(1)

/** A # word being typed right before the cursor: what follows # so far (a tag), or null. */
fun tagTokenAtCursor(text: String, cursor: Int): String? =
    TAG_AT_CURSOR.find(text.substring(0, cursor.coerceIn(0, text.length)))?.groupValues?.get(1)

/**
 * [text] with [prefix] (";", "~", "@", "at ", "#") written at [cursor], set apart from the words around it: what
 * follows it is typed next, so the cursor is right after it.
 */
fun startToken(text: String, cursor: Int, prefix: String): TextEdit {
    val cut = cursor.coerceIn(0, text.length)
    val before = text.substring(0, cut).let { if (it.isEmpty() || it.last().isWhitespace()) it else "$it " }
    val after = text.substring(cut).let { if (it.isEmpty() || it.first().isWhitespace()) it else " $it" }
    return TextEdit(before + prefix + after, before.length + prefix.length)
}

/**
 * [text] without the [prefix] [startToken] wrote right before [cursor], when nothing was typed after it, and without
 * the space it was set apart with; null when it isn't there.
 */
fun dropEmptyToken(text: String, cursor: Int, prefix: String): TextEdit? {
    val cut = cursor.coerceIn(0, text.length)
    val before = text.substring(0, cut)
    if (!before.endsWith(prefix)) return null
    val after = text.substring(cut)
    val kept = before.dropLast(prefix.length).let { if (it.endsWith(" ") && (after.isEmpty() || after.first().isWhitespace())) it.dropLast(1) else it }
    return TextEdit(kept + after, kept.length)
}

fun String.cap(): String = replaceFirstChar { it.uppercase() }

/** This range of [s] without the spaces at its ends, and inside it (a lowercase text can be a little longer). */
private fun IntRange.trimmedIn(s: String): IntRange {
    var a = first.coerceAtLeast(0)
    var b = last.coerceAtMost(s.length - 1)
    while (a <= b && s[a].isWhitespace()) a++
    while (b >= a && s[b].isWhitespace()) b--
    return a..b
}

/** "tomorrow" → "Tomorrow", "3/11" → "Tue 3 Nov". */
fun dateWordLabel(word: String): String =
    if (DAY_MONTH.matches(word)) dateLabel(LocalDate.now().plusDays(dayOffset(word).toLong())) else word.cap()

/** The word to write for [day]: "today", "tomorrow", or "5/12" (day and month), which [dayOffset] reads back. */
fun dateWordFor(day: LocalDate, today: LocalDate = LocalDate.now()): String = when (day) {
    today -> "today"
    today.plusDays(1) -> "tomorrow"
    else -> "${day.dayOfMonth}/${day.monthValue}"
}

private val weekdayWord = Regex("^(?:mon|tue|wed|thu|fri|sat|sun|luned|marted|mercoled|gioved|venerd|sabato|domenica)")

// compiled once: the helpers below run at every key typed
private val SPACES = Regex("\\s+")
private val HOUR_MINUTES = Regex("(\\d{1,2}):(\\d{2})")
private val DAY_MONTH = Regex("(\\d{1,2})/(\\d{1,2})")
private val NEXT_WORD = Regex("^next\\s+|^(?:il\\s+|la\\s+)?prossim[oa]\\s+|\\s+prossim[oa]$")
private val TIME_WRITTEN = Regex("(\\d{1,2})(?::(\\d{2}))?\\s?(am|pm)?")
private val PLACE_AT_CURSOR = Regex("(?i)\\b(?:at|in)\\s+(?:the\\s+)?((?:[\\p{L}][\\p{L}\\p{N}' -]*)?)$")
private val REMINDER_AT_CURSOR = Regex("(?<!\\S);\\S*(?:\\s+\\S+){0,2}\\s+(?:at\\s+\\S*)?$")
private val PROJECT_AT_CURSOR = Regex("(?<![\\p{L}\\p{N}&])&([\\p{L}\\p{N}_-]*)$")
private val PERSON_AT_CURSOR = Regex("(?<!\\S)@([\\p{L}\\p{N}_]*)$")
private val TAG_AT_CURSOR = Regex("(?<![\\w#-])#([\\w-]*)$")

/**
 * Which of [words] (the days a menu offers: "tomorrow", "fri") is the one [written]: the same word, or the same
 * weekday ("friday", "venerdì" are "fri"), or else the first that falls on that day ("6/11" on a Thursday is
 * "tomorrow"); -1 for none. Only one, though tomorrow may be a Friday.
 */
fun dayChoice(written: String?, words: List<String>, today: LocalDate = LocalDate.now()): Int {
    val w = written?.lowercase()?.trim() ?: return -1
    val weekday = { s: String -> weekdayWord.containsMatchIn(s) }
    val same = words.indexOfFirst { it == w || (weekday(it) && weekday(w) && dayOffset(it, today) == dayOffset(w, today)) }
    if (same >= 0) return same
    val on = dayOffset(w, today)
    return words.indexOfFirst { dayOffset(it, today) == on }
}

/** "17:30", a time as it is written for a task ("at 17:30", "by fri 17:30"). */
fun timeWordFor(time: LocalTime): String = String.format(Locale.ROOT, "%d:%02d", time.hour, time.minute)

/** Days from [today] for a date word ("tomorrow", "fri", "3/11", "domani", "venerdì"). */
fun dayOffset(word: String, today: LocalDate = LocalDate.now()): Int {
    val w = word.lowercase().trim()
    when {
        w in setOf("today", "tonight", "oggi", "stasera", "stanotte") -> return 0
        w == "tomorrow" || w == "domani" -> return 1
        w == "dopodomani" -> return 2
        w == "next week" || w.contains("settimana") -> return 7
    }
    DAY_MONTH.matchEntire(w)?.let { m ->
        val date = dayMonthDate(m.groupValues[1].toInt(), m.groupValues[2].toInt(), today) ?: return 0
        return (date.toEpochDay() - today.toEpochDay()).toInt()
    }
    // "next monday", "lunedì prossimo": the weekday after today, a week on when today is that day
    val next = NEXT_WORD.find(w)
    val day = if (next == null) w else w.removeRange(next.range).trim()
    val dow = when (day.take(3)) {
        "mon", "lun" -> DayOfWeek.MONDAY
        "tue", "mar" -> DayOfWeek.TUESDAY
        "wed", "mer" -> DayOfWeek.WEDNESDAY
        "thu", "gio" -> DayOfWeek.THURSDAY
        "fri", "ven" -> DayOfWeek.FRIDAY
        "sat", "sab" -> DayOfWeek.SATURDAY
        "sun", "dom" -> DayOfWeek.SUNDAY
        else -> return 0
    }
    val ahead = (dow.value - today.dayOfWeek.value + 7) % 7
    return if (next != null && ahead == 0) 7 else ahead
}

/** False only for a day and month that no year has ("31/02", "12/31"); any other day word is true. */
fun dayWordExists(word: String): Boolean {
    val m = DAY_MONTH.matchEntire(word.trim()) ?: return true
    return dayMonthDate(m.groupValues[1].toInt(), m.groupValues[2].toInt(), LocalDate.now()) != null
}

/** The first [day]/[month] from [today] on: this year's, or the next year that has it ("29/02"); null if none. */
private fun dayMonthDate(day: Int, month: Int, today: LocalDate): LocalDate? =
    (today.year..today.year + 4).firstNotNullOfOrNull { y ->
        runCatching { LocalDate.of(y, month, day) }.getOrNull()?.takeUnless { it.isBefore(today) }
    }

/** "5pm" → "5:00 PM", "17:30" → "5:30 PM". */
fun formatTime(raw: String): String {
    val m = TIME_WRITTEN.matchEntire(raw.trim().lowercase()) ?: return raw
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
