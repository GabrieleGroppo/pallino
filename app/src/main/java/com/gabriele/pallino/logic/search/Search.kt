package com.gabriele.pallino.logic.search

import com.gabriele.pallino.data.ME
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.logic.daysFrom
import java.time.LocalDate

// compiled once, not at every call
private val ASKS_NOTES = Regex("\\bnotes?\\b")
private val ASKS_TASKS = Regex("\\btasks?\\b|\\bto-?dos?\\b")
private val ASKS_DUE = Regex("\\b(due|this week|upcoming|deadlines?)\\b")
private val ASKS_MINE = Regex("assigned to me|\\bmine\\b|\\bmy tasks\\b")
private val PUNCTUATION = Regex("[?!.,’']")
private val SPACES = Regex("\\s+")


private val STOP = listOf(
    "what", "whats", "is", "are", "the", "a", "an", "about", "for", "of", "in", "on", "to", "me", "my", "mine",
    "notes", "note", "tasks", "task", "todo", "todos", "to-do", "to-dos", "due", "this", "week", "upcoming",
    "deadline", "deadlines", "assigned", "show", "all", "with", "and", "i", "have",
)

/** What a search looks through: everything, or only tasks or notes. */
enum class SearchType { All, Tasks, Notes }

/**
 * What a search shows. [type] is what it looks through; [space] the space searched (null for all), which the
 * query can name ([spaceFromQuery]); [interpretation] says how a question was understood, or is empty.
 */
data class SearchResults(
    val type: SearchType = SearchType.All,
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
    query: String, typeChoice: SearchType, spaceChoice: SpaceId?, tasks: List<Task>, notes: List<Note>, spaces: List<Space>,
    today: LocalDate,
): SearchResults = Search(query, typeChoice, spaceChoice, tasks, notes, spaces, today).let {
    SearchResults(it.type, it.space, it.spaceFromQuery, it.taskMatches, it.noteMatches, it.noQuery, it.showTasks, it.showNotes, it.nothing, it.interpretation)
}

private class Search(
    query: String, typeChoice: SearchType, spaceChoice: SpaceId?, tasks: List<Task>, notes: List<Note>, spaces: List<Space>,
    today: LocalDate,
) {
    private val q = query.trim().lowercase()
    val spaceFromQuery: SpaceId? = spaces.lastOrNull { q.contains(it.name.lowercase()) }?.id
    /** The space searched, or null for all of them. */
    val space: SpaceId? = spaceFromQuery ?: spaceChoice
    /** What the query asks for ("notes about…", "tasks due this week"), or null. */
    private var qType: SearchType? = null
    private var pred: ((Task) -> Boolean)? = null
    private var what = ""

    init {
        if (ASKS_NOTES.containsMatchIn(q)) qType = SearchType.Notes
        if (ASKS_TASKS.containsMatchIn(q)) qType = SearchType.Tasks
        if (ASKS_DUE.containsMatchIn(q)) {
            pred = { t -> listOfNotNull(t.day, t.deadline).any { daysFrom(today, it) <= 7 } }; what = "tasks due this week"; qType = SearchType.Tasks
        }
        if (ASKS_MINE.containsMatchIn(q)) {
            pred = { it.who == ME }; what = "tasks assigned to you"; qType = SearchType.Tasks
        }
    }

    val type = if (typeChoice == SearchType.All) qType ?: typeChoice else typeChoice
    private val words = q.replace(PUNCTUATION, "").split(SPACES).filter { it.length > 1 && it !in STOP && it !in spaces.map { s -> s.name.lowercase() } }
    private fun hit(hay: String) = words.all { hay.lowercase().contains(it) }

    val taskMatches = if (type == SearchType.Notes) emptyList() else tasks.filter { t ->
        (space == null || t.space == space) && (pred?.invoke(t) ?: true) && hit(t.title + " " + t.desc + " " + t.tags.joinToString(" ") { "#$it" })
    }
    val noteMatches = if (type == SearchType.Tasks || pred != null) emptyList() else notes.filter { n ->
        !n.isTemplate && (space == null || n.space == space) && hit(n.title + " " + n.body + " " + n.tags.joinToString(" ") { "#$it" })
    }.sortedWith(compareBy({ it.archived }, { !it.pinned })) // archived ones too, after the others

    val noQuery = q.isEmpty()
    val showTasks = taskMatches.isNotEmpty() && (!noQuery || type == SearchType.Tasks)
    val showNotes = noteMatches.isNotEmpty() && (!noQuery || type != SearchType.Tasks)
    val nothing = !noQuery && taskMatches.isEmpty() && noteMatches.isEmpty()
    val interpretation: String =
        if (q.isNotEmpty() && (pred != null || qType != null || spaceFromQuery != null)) {
            "Showing " + what.ifEmpty { when (qType) { SearchType.Notes -> "notes"; SearchType.Tasks -> "tasks"; else -> "everything" } } +
                (spaces.firstOrNull { it.id == spaceFromQuery }?.let { " in " + it.name } ?: "") +
                (if (words.isNotEmpty()) " matching “" + words.joinToString(" ") + "”" else "")
        } else ""
}

