package com.gabriele.pallino.logic

import com.gabriele.pallino.data.ME
import com.gabriele.pallino.data.ProjectId
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.tasks.TaskStatus
import com.gabriele.pallino.logic.tasks.statusAt
import java.time.LocalDateTime

// compiled once, not at every call
private val WORD = Regex("[\\p{L}\\p{N}]+")
private val SENTENCE_END = Regex("[.!?;\\n]+")


/**
 * The "AI" ranking behind the Focus page. In the prototype it is a transparent score built from
 * priority, due day, deadline, who the task is assigned to and what each space's prompt asks for;
 * every point it adds comes with the reason shown to the user.
 */
enum class Bucket(val title: String, val hint: String) {
    Now("Do now", "Urgent or due today"),
    Next("Up next", "Coming up in the next days"),
    Later("Later", "Can wait"),
}

/**
 * [reasons] are said whole ("Deadline tomorrow 5:00 PM"), as the review and a task's page show them; [marks] are the
 * same reasons as a list shows them, an icon beside the value alone.
 */
data class Ranked(val task: Task, val score: Int, val reasons: List<String>, val bucket: Bucket, val marks: List<Mark> = emptyList())

/**
 * A reason as a list shows it: what it is [about], for its icon, and its [value] alone ("!!", "Tomorrow 5:00 PM");
 * [said] is the whole reason, for whoever can't see the icon. In progress has none: the task's ring says it.
 */
data class Mark(val about: About, val value: String, val said: String) {
    enum class About { Priority, Day, Late, Deadline, DeadlinePassed, Assigned, Prompt, Part }
}

/**
 * What a space's prompt asks for, as the rule-based stand-in for the AI reads it: the words of sentences
 * that put something first, and of the ones that say something can wait.
 */
data class SpaceGuide(
    /** Word stem → the word as written, for what comes first. */
    val focus: Map<String, String> = emptyMap(),
    /** The same, for what can wait. */
    val later: Map<String, String> = emptyMap(),
) {
    val isEmpty get() = focus.isEmpty() && later.isEmpty()
}

/** Everything [rank] looks at beyond the task itself. */
data class FocusContext(
    val guides: Map<SpaceId, SpaceGuide> = emptyMap(),
    val projectNames: Map<ProjectId, String> = emptyMap(),
    val spaceNames: Map<SpaceId, String> = emptyMap(),
    /** The spaces with people besides you: only there does a task being yours tell it from the others. */
    val withOthers: Set<SpaceId> = emptySet(),
    /** For a deadline today: whether its time has passed. */
    val now: LocalDateTime = LocalDateTime.now(),
)

private val laterMarkers = listOf(
    "can wait", "later", "not urgent", "low priority", "less important", "ignore", "no rush",
    "può aspettare", "possono aspettare", "dopo", "non urgent", "meno important", "ignora", "con calma",
)

private val stopWords = setOf(
    // English
    "the", "and", "for", "with", "that", "this", "these", "those", "them", "they", "then", "than", "come", "comes",
    "first", "matter", "matters", "priority", "important", "most", "more", "month", "week", "weeks", "before",
    "after", "later", "wait", "urgent", "deadline", "deadlines", "always", "only", "when", "from", "into", "about",
    "less", "rush", "ignore", "should", "must", "want", "need", "things", "stuff", "anything", "everything",
    // Italian
    "della", "delle", "degli", "dello", "nella", "nelle", "sono", "viene", "vengono", "prima", "dopo", "questo",
    "questa", "questi", "queste", "mese", "settimana", "settimane", "priorità", "importante", "importanti",
    "aspettare", "possono", "può", "urgente", "urgenti", "scadenza", "scadenze", "sempre", "solo", "quando",
    "meno", "calma", "ignora", "tutto", "tutte", "tutti", "cose",
)

/** "exams" and "exam", "esami" and "esame" count as the same word. */
fun stem(word: String): String {
    val w = word.lowercase()
    return if (w.length >= 5 && w.last() in "saeiou") w.dropLast(1) else w
}

private fun words(text: String) = WORD.findAll(text.lowercase()).map { it.value }

/** Reads a space prompt like "The thesis comes first. Reading groups can wait." */
fun spaceGuide(prompt: String): SpaceGuide {
    val focus = linkedMapOf<String, String>()
    val later = linkedMapOf<String, String>()
    prompt.split(SENTENCE_END).forEach { sentence ->
        val s = sentence.lowercase()
        val target = if (laterMarkers.any { it in s }) later else focus
        words(s).filter { it.length >= 4 && it !in stopWords }.forEach { target.putIfAbsent(stem(it), it) }
    }
    return SpaceGuide(focus, later - focus.keys)
}

fun rank(t: Task, context: FocusContext = FocusContext()): Ranked {
    var score = 0
    val reasons = mutableListOf<String>()
    val marks = mutableListOf<Mark>()
    fun because(about: Mark.About, value: String, said: String) {
        reasons += said
        marks += Mark(about, value, said)
    }
    when (t.prio) {
        1 -> { score += 40; because(Mark.About.Priority, prioMarks(1), "!!! Urgent") }
        2 -> { score += 25; because(Mark.About.Priority, prioMarks(2), "!! High") }
        3 -> { score += 12; because(Mark.About.Priority, prioMarks(3), "! Medium") }
    }
    // no date (Inbox): nothing for the day
    t.day?.let { date ->
        val day = daysFrom(context.now.toLocalDate(), date)
        when {
            day < 0 -> { score += 35; because(Mark.About.Late, "Overdue", "Overdue") }
            day == 0 -> {
                score += 30
                if (t.time.isNotEmpty()) because(Mark.About.Day, "Today ${t.time}", "Today ${t.time}") else because(Mark.About.Day, "Today", "Due today")
            }
            day == 1 -> { score += 15; because(Mark.About.Day, "Tomorrow", "Tomorrow") }
            day <= 7 -> score += 5
        }
    }
    // the deadline isn't when the task is done (it gives no day), so on its own it brings the task forward:
    // passed or today is Do now, tomorrow the top of Up next
    t.deadline?.let { date ->
        val d = daysFrom(context.now.toLocalDate(), date)
        val at = if (t.deadlineTime.isEmpty()) "" else " ${t.deadlineTime}"
        val passed = d < 0 || (d == 0 && timeOf(t.deadlineTime)?.isBefore(context.now.toLocalTime()) == true)
        when {
            passed -> { score += 60; because(Mark.About.DeadlinePassed, "Passed", "Deadline passed") }
            d == 0 -> { score += 55; because(Mark.About.Deadline, "Today$at", "Deadline today$at") }
            d == 1 -> { score += 40; because(Mark.About.Deadline, "Tomorrow$at", "Deadline tomorrow$at") }
            d <= 3 -> { score += 25; because(Mark.About.Deadline, "In $d days", "Deadline in $d days") }
            d <= 7 -> score += 10
        }
    }
    // started, by hand or by its time: better finished than left halfway
    if (t.statusAt(context.now) == TaskStatus.InProgress) { score += 20; reasons += "In progress" }
    when (t.who) {
        ME -> if (t.space in context.withOthers) { score += 10; because(Mark.About.Assigned, "You", "Assigned to you") }
        "" -> Unit // nobody's: no change
        else -> score -= 5 // someone else owns it
    }
    context.guides[t.space]?.takeUnless { it.isEmpty }?.let { g ->
        val space = context.spaceNames[t.space] ?: "this space"
        val text = (words(t.title + " " + t.desc + " " + t.tags.joinToString(" ") + " " + context.projectNames[t.projectId].orEmpty()))
            .map(::stem).toSet()
        val hit = g.focus.entries.firstOrNull { it.key in text }?.value
        val wait = g.later.entries.firstOrNull { it.key in text }?.value
        when {
            hit != null -> { score += 15; because(Mark.About.Prompt, "$hit first", "$space prompt: $hit first") }
            wait != null -> { score -= 15; because(Mark.About.Prompt, "$wait can wait", "$space prompt: $wait can wait") }
        }
    }
    return Ranked(t, score, reasons, bucketFor(score), marks)
}

private fun bucketFor(score: Int) = when {
    score >= 55 -> Bucket.Now
    score >= 25 -> Bucket.Next
    else -> Bucket.Later
}

/**
 * Open tasks you can actually do, most important first. A task whose subtasks are still open is left out:
 * its subtasks show up instead, each saying which task it belongs to.
 */
fun rankAll(tasks: List<Task>, context: FocusContext = FocusContext()): List<Ranked> {
    val byId = tasks.associateBy { it.id }
    val hasOpenSubtasks = tasks.filter { !it.done }.mapNotNull { it.parentId }.toSet()
    return tasks.filter { !it.done && it.id !in hasOpenSubtasks }
        .map { t ->
            val r = rank(t, context)
            val parent = t.parentId?.let(byId::get) ?: return@map r
            // a step of something important is nearly as important (ranking only: the subtask's own data is untouched)
            val score = maxOf(r.score, rank(parent, context).score - 5)
            val part = "Part of “${parent.title}”"
            r.copy(
                score = score, reasons = listOf(part) + r.reasons, bucket = bucketFor(score),
                marks = listOf(Mark(Mark.About.Part, parent.title, part)) + r.marks,
            )
        }
        .sortedWith(compareByDescending<Ranked> { it.score }.thenBy(nullsLast()) { it.task.day }.thenBy(nullsLast()) { it.task.deadline })
}

/** What [rank] reads beyond the task: each space's prompt and name, whether it has other people, the projects' names. */
fun focusContextOf(spaces: List<com.gabriele.pallino.data.Space>, projects: List<com.gabriele.pallino.data.Project>, now: LocalDateTime = LocalDateTime.now()) =
    FocusContext(
        spaces.associate { it.id to spaceGuide(it.prompt) }, projects.associate { it.id to it.name }, spaces.associate { it.id to it.name },
        spaces.filter { it.people.isNotEmpty() }.mapTo(mutableSetOf()) { it.id }, now,
    )
