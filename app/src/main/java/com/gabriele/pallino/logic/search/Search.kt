package com.gabriele.pallino.logic.search

import com.gabriele.pallino.data.ME
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.logic.daysFrom
import java.time.LocalDate

private val STOP = listOf(
    "what", "whats", "is", "are", "the", "a", "an", "about", "for", "of", "in", "on", "to", "me", "my", "mine",
    "notes", "note", "tasks", "task", "todo", "todos", "to-do", "to-dos", "due", "this", "week", "upcoming",
    "deadline", "deadlines", "assigned", "show", "all", "with", "and", "i", "have",
)

/**
 * What a search shows. [type] is "all", "tasks" or "notes"; [space] the space searched (null for all), which the
 * query can name ([spaceFromQuery]); [interpretation] says how a question was understood, or is empty.
 */
data class SearchResults(
    val type: String = "all",
    val space: SpaceId? = null,
    val spaceFromQuery: SpaceId? = null,
    val taskMatches: List<Task> = emptyList(),
    val noteMatches: List<Note> = emptyList(),
    val noQuery: Boolean = true,
    val showTasks: Boolean = false,
    val showNotes: Boolean = false,
    val nothing: Boolean = false,
    val interpretation: String = "",
)

/** The design's "ask" search: keywords plus a few understood phrases (due this week, assigned to me, a space name). */
fun search(
    query: String, typeChoice: String, spaceChoice: SpaceId?, tasks: List<Task>, notes: List<Note>, spaces: List<Space>,
    today: LocalDate,
): SearchResults = Search(query, typeChoice, spaceChoice, tasks, notes, spaces, today).let {
    SearchResults(it.type, it.space, it.spaceFromQuery, it.taskMatches, it.noteMatches, it.noQuery, it.showTasks, it.showNotes, it.nothing, it.interpretation)
}

private class Search(
    query: String, typeChoice: String, spaceChoice: SpaceId?, tasks: List<Task>, notes: List<Note>, spaces: List<Space>,
    today: LocalDate,
) {
    private val q = query.trim().lowercase()
    val spaceFromQuery: SpaceId? = spaces.lastOrNull { q.contains(it.name.lowercase()) }?.id
    /** The space searched, or null for all of them. */
    val space: SpaceId? = spaceFromQuery ?: spaceChoice
    private var qType = ""
    private var pred: ((Task) -> Boolean)? = null
    private var what = ""

    init {
        if (Regex("\\bnotes?\\b").containsMatchIn(q)) qType = "notes"
        if (Regex("\\btasks?\\b|\\bto-?dos?\\b").containsMatchIn(q)) qType = "tasks"
        if (Regex("\\b(due|this week|upcoming|deadlines?)\\b").containsMatchIn(q)) {
            pred = { t -> listOfNotNull(t.day, t.deadline).any { daysFrom(today, it) <= 7 } }; what = "tasks due this week"; qType = "tasks"
        }
        if (Regex("assigned to me|\\bmine\\b|\\bmy tasks\\b").containsMatchIn(q)) {
            pred = { it.who == ME }; what = "tasks assigned to you"; qType = "tasks"
        }
    }

    val type = if (typeChoice == "all" && qType.isNotEmpty()) qType else typeChoice
    private val words = q.replace(Regex("[?!.,’']"), "").split(Regex("\\s+")).filter { it.length > 1 && it !in STOP && it !in spaces.map { s -> s.name.lowercase() } }
    private fun hit(hay: String) = words.all { hay.lowercase().contains(it) }

    val taskMatches = if (type == "notes") emptyList() else tasks.filter { t ->
        (space == null || t.space == space) && (pred?.invoke(t) ?: true) && hit(t.title + " " + t.desc + " " + t.tags.joinToString(" ") { "#$it" })
    }
    val noteMatches = if (type == "tasks" || pred != null) emptyList() else notes.filter { n ->
        !n.isTemplate && (space == null || n.space == space) && hit(n.title + " " + n.body + " " + n.tags.joinToString(" ") { "#$it" })
    }.sortedWith(compareBy({ it.archived }, { !it.pinned })) // archived ones too, after the others

    val noQuery = q.isEmpty()
    val showTasks = taskMatches.isNotEmpty() && (!noQuery || type == "tasks")
    val showNotes = noteMatches.isNotEmpty() && (!noQuery || type != "tasks")
    val nothing = !noQuery && taskMatches.isEmpty() && noteMatches.isEmpty()
    val interpretation: String =
        if (q.isNotEmpty() && (pred != null || qType.isNotEmpty() || spaceFromQuery != null)) {
            "Showing " + what.ifEmpty { if (qType == "notes") "notes" else if (qType == "tasks") "tasks" else "everything" } +
                (spaces.firstOrNull { it.id == spaceFromQuery }?.let { " in " + it.name } ?: "") +
                (if (words.isNotEmpty()) " matching “" + words.joinToString(" ") + "”" else "")
        } else ""
}

