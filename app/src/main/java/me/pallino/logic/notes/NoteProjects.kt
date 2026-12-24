package me.pallino.logic.notes

import me.pallino.data.MAX_TAGS
import me.pallino.data.Note
import me.pallino.data.Project
import me.pallino.data.ProjectId
import me.pallino.data.SpaceId
import me.pallino.logic.isTagLine
import me.pallino.logic.noteTags
import me.pallino.logic.projectSlug
import me.pallino.logic.projectKey

/*
 * A note belongs to one project or more. The first is the one it is in ([Note.projectId]), as a task;
 * the others are the tags that call up a project of its space, as "#" does everywhere: written in its text, or kept
 * apart from it. So nothing changes in the database, in the files and in what is synced.
 */

/** How many projects a note can be in: the one it is in, and one for each of its tags. */
const val MAX_NOTE_PROJECTS = 1 + MAX_TAGS

/** What makes a tag call up a project; one with nothing but signs in its name is itself. */
private fun keyOf(name: String) = projectKey(name).ifEmpty { name.trim().lowercase() }

/** The [projects] a note of [space] is in: [first], then those its [tags] call up. */
fun projectsOfNote(space: SpaceId, first: ProjectId?, tags: List<String>, projects: List<Project>): List<Project> {
    if (first == null && tags.isEmpty()) return emptyList()
    val here = projects.filter { it.space == space }
    val called = tags.map(::keyOf)
    return listOfNotNull(here.firstOrNull { it.id == first }) + called.mapNotNull { key -> here.firstOrNull { it.id != first && keyOf(it.name) == key } }.distinct()
}

/** Whether tag [tag] calls up one of [projects]: it is kept apart from a note's text, where no other tag is. */
fun callsUp(tag: String, projects: List<Project>): Boolean = keyOf(tag).let { key -> projects.any { keyOf(it.name) == key } }

/** A note's project, tags and text, after a project was added to it or taken away. */
data class NotePlaces(val first: ProjectId?, val tags: List<String>, val body: String)

/** [places] with [project] too; as they are when it is there already, or there is no room for one more. */
fun withProject(places: NotePlaces, project: Project): NotePlaces = when {
    places.first == project.id || places.tags.any { keyOf(it) == keyOf(project.name) } -> places
    places.first == null -> places.copy(first = project.id)
    places.tags.size >= MAX_TAGS -> places
    else -> places.copy(tags = places.tags + projectSlug(project.name))
}

/**
 * [places] without [project]; one of [others] called up by a tag takes the first place left empty. Where the text calls
 * it up, only the "#" goes, so that the sentence stays; on a line of tags alone, the tag does.
 */
fun withoutProject(places: NotePlaces, project: Project, others: List<Project>): NotePlaces {
    val key = keyOf(project.name)
    val written = noteTags(places.body).filter { keyOf(it) == key }
    val body = written.fold(places.body) { text, tag -> withoutHash(text, tag) }
    val tags = places.tags.filter { keyOf(it) != key }
    if (places.first != project.id) return NotePlaces(places.first, tags, body)
    val inText = noteTags(body).map(::keyOf).toSet()
    // one written in the text is there by itself: only one kept apart can move up
    val next = tags.firstOrNull { keyOf(it) !in inText && callsUp(it, others) }
    return NotePlaces(others.firstOrNull { next != null && keyOf(it.name) == keyOf(next) }?.id, tags - listOfNotNull(next).toSet(), body)
}

private fun withoutHash(text: String, tag: String): String {
    if (!hasTag(text.split('\n').filterNot(::isTagLine).joinToString("\n"), tag)) return withoutTagWritten(text, tag)
    val re = Regex("(?<![\\w#&/])#(?=" + Regex.escape(tag) + "(?![\\p{L}\\p{N}_-]))", RegexOption.IGNORE_CASE)
    return replaceInProse(text, re) { "" }
}

/** [note] once [old], a project it is in by a tag, is called [name]: its tag is the new name, in its text too. */
fun withProjectRenamed(note: Note, old: String, name: String): Note {
    val key = keyOf(old)
    if (note.tags.none { keyOf(it) == key } || keyOf(name) == key) return note
    val slug = projectSlug(name)
    val body = noteTags(note.body).filter { keyOf(it) == key }.fold(note.body) { text, tag ->
        val re = Regex("(?<![\\w#&/])#" + Regex.escape(tag) + "(?![\\p{L}\\p{N}_-])", RegexOption.IGNORE_CASE)
        replaceInProse(text, re) { "#$slug" }
    }
    return note.copy(body = body, tags = note.tags.map { if (keyOf(it) == key) slug else it })
}
