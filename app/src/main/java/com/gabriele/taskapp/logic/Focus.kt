package com.gabriele.taskapp.logic

import com.gabriele.taskapp.data.Task

/**
 * The "AI" ranking behind the Focus page. In the prototype it is a transparent score built from
 * priority, due day, deadline and who the task is assigned to; every point it adds comes with the
 * reason shown to the user.
 */
enum class Bucket(val title: String, val hint: String) {
    Now("Do now", "Urgent or due today"),
    Next("Up next", "Coming up in the next days"),
    Later("Later", "Can wait"),
}

data class Ranked(val task: Task, val score: Int, val reasons: List<String>, val bucket: Bucket)

fun rank(t: Task): Ranked {
    var score = 0
    val reasons = mutableListOf<String>()
    when (t.prio) {
        1 -> { score += 40; reasons += "P1 · urgent" }
        2 -> { score += 25; reasons += "P2 · high" }
        3 -> { score += 12; reasons += "P3" }
    }
    when {
        t.day < 0 -> { score += 35; reasons += "Overdue" }
        t.day == 0 -> { score += 30; reasons += if (t.time.isNotEmpty()) "Today ${t.time}" else "Due today" }
        t.day == 1 -> { score += 15; reasons += "Tomorrow" }
        t.day <= 7 -> score += 5
    }
    t.deadline?.let { d ->
        when {
            d <= 1 -> { score += 25; reasons += if (d <= 0) "Deadline today" else "Deadline tomorrow" }
            d <= 3 -> { score += 15; reasons += "Deadline in $d days" }
            d <= 7 -> score += 5
        }
    }
    when (t.who) {
        "G" -> { score += 10; reasons += "Assigned to you" }
        "" -> {}
        else -> score -= 5 // someone else owns it
    }
    val bucket = when {
        score >= 55 -> Bucket.Now
        score >= 25 -> Bucket.Next
        else -> Bucket.Later
    }
    return Ranked(t, score, reasons, bucket)
}

/** Open tasks, most important first. */
fun rankAll(tasks: List<Task>): List<Ranked> =
    tasks.filter { !it.done }.map(::rank).sortedWith(compareByDescending<Ranked> { it.score }.thenBy { it.task.day })
