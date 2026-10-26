package com.gabriele.taskapp.logic

import com.gabriele.taskapp.data.Task
import com.gabriele.taskapp.data.dateLabel
import com.gabriele.taskapp.data.dayLabel

/**
 * Meeting mode. In the prototype the "AI" replays a scripted meeting for the current space: each line can
 * carry a task (written in the task language, so it goes through the same parser) or a point for the minutes.
 */
data class MeetingLine(
    val speaker: String,
    val text: String,
    val task: String? = null,
    val decision: String? = null,
    val note: String? = null,
)

data class MeetingScript(val title: String, val participants: List<String>, val lines: List<MeetingLine>)

/** One script per space, in the same order as [com.gabriele.taskapp.data.Spaces]. */
val MeetingScripts = listOf(
    MeetingScript(
        "Thesis check-in", listOf("Gabriele", "Prof. Rossi"),
        listOf(
            MeetingLine("Prof. Rossi", "Let's look at where you are with the literature review."),
            MeetingLine("Gabriele", "I've covered federated learning, I'm still missing the privacy part.",
                note = "Literature review: federated learning done, privacy section missing"),
            MeetingLine("Prof. Rossi", "Focus on differential privacy. Read the Abadi paper first, by Friday.",
                task = "Read the Abadi paper on differential privacy by friday p2 @gabriele #thesis"),
            MeetingLine("Prof. Rossi", "We'll use the hospital dataset, I'll send you access this week.",
                decision = "Dataset: the hospital dataset (Prof. Rossi sends access)"),
            MeetingLine("Gabriele", "Should I start on the experiments?"),
            MeetingLine("Prof. Rossi", "Yes, a first baseline next week.",
                task = "Run a first baseline experiment next week p1 @gabriele #thesis"),
            MeetingLine("Prof. Rossi", "And send me an outline of chapter two before Thursday.",
                task = "Send the chapter 2 outline to Prof. Rossi by thursday p2 @gabriele #thesis"),
            MeetingLine("Gabriele", "Great. Same slot next Monday?", decision = "Next check-in: Monday, same time"),
        ),
    ),
    MeetingScript(
        "Flat meeting", listOf("Gabriele", "Marta", "Luca"),
        listOf(
            MeetingLine("Marta", "So, the electricity bill came. It's 84 euros.", note = "Electricity bill: €84, split three ways"),
            MeetingLine("Gabriele", "I can pay it today and we split it.", task = "Pay the electricity bill today p2 @gabriele #home"),
            MeetingLine("Luca", "We're out of dish soap and coffee.", task = "Buy dish soap and coffee tomorrow @luca #groceries"),
            MeetingLine("Marta", "Cleaning rota: I'll take the kitchen this week.", decision = "Marta cleans the kitchen this week"),
            MeetingLine("Luca", "The landlord comes Saturday at 10am to check the boiler.",
                task = "Be home for the boiler check sat 10am p1 @gabriele #home"),
            MeetingLine("Gabriele", "Fine, I'll be there."),
        ),
    ),
    MeetingScript(
        "Rotaract board meeting", listOf("Gabriele", "Luca", "Marta"),
        listOf(
            MeetingLine("Luca", "Let's start with the charity dinner. We have 60 confirmed guests so far.",
                note = "60 guests confirmed for the charity dinner"),
            MeetingLine("Marta", "The caterer wants the final menu by Thursday.",
                task = "Send the final menu to the caterer by thursday p1 @gabriele #dinner"),
            MeetingLine("Gabriele", "I'll send it, I just need the vegetarian option."),
            MeetingLine("Luca", "Let's go with the risotto, everyone liked it last time.", decision = "Vegetarian main: risotto"),
            MeetingLine("Marta", "For sponsors, the bakery said yes. The bookshop hasn't answered.",
                note = "Bakery confirmed as sponsor, bookshop still pending"),
            MeetingLine("Luca", "Marta, can you call the bookshop tomorrow?",
                task = "Call the bookshop about sponsorship tomorrow p2 @marta #sponsors"),
            MeetingLine("Gabriele", "We also need a projector for the slideshow."),
            MeetingLine("Luca", "I'll ask the venue by Friday.", task = "Ask the venue about a projector by friday @luca #dinner"),
            MeetingLine("Marta", "Next board meeting same time in two weeks?", decision = "Next board meeting in two weeks, same time"),
            MeetingLine("Luca", "Perfect. Thanks everyone."),
        ),
    ),
)

private val FirstNames = mapOf("G" to "Gabriele", "L" to "Luca", "M" to "Marta")

/** "Luca, by Fri 30 Oct" style suffix for an action item. */
fun taskMeta(t: Task): String = listOfNotNull(
    FirstNames[t.who] ?: t.who.ifEmpty { null },
    t.deadline?.let { "by " + dateLabel(it) } ?: dayLabel(t.day).let { if (t.time.isNotEmpty()) "$it, ${t.time}" else it },
).joinToString(" · ")

/** The minutes the meeting mode writes, as a Markdown note body. */
fun minutesMarkdown(script: MeetingScript, heard: List<MeetingLine>, tasks: List<Task>): String = buildString {
    append("**Participants:** ").append(script.participants.joinToString(", ")).append('\n')
    val decisions = heard.mapNotNull { it.decision }
    val notes = heard.mapNotNull { it.note }
    if (decisions.isNotEmpty()) {
        append("\n## Decisions\n")
        decisions.forEach { append("- ==").append(it).append("==\n") }
    }
    if (notes.isNotEmpty()) {
        append("\n## Notes\n")
        notes.forEach { append("- ").append(it).append('\n') }
    }
    if (tasks.isNotEmpty()) {
        append("\n## Action items\n")
        // once saved, each action item is linked to its task ("^id"); who and when live on the task
        tasks.forEach { append("- [ ] ").append(it.title).append(if (it.id > 0) " ^${it.id}" else "").append('\n') }
    }
}.trimEnd()
