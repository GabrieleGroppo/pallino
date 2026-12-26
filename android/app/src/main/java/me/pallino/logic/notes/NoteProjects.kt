package me.pallino.logic.notes

import me.pallino.data.Note
import me.pallino.data.Project
import me.pallino.data.ProjectId
import me.pallino.data.SpaceId
import me.pallino.logic.isTagLine
import me.pallino.logic.noteTags
import me.pallino.logic.projectSlug
import me.pallino.logic.projectKey

/*
 * A note belongs to one project, or to none: the one it is in ([Note.projectId]), as a task; without it, the first of its
 * tags that calls up a project of its space, as "#" does everywhere. A note put in more than one by a version before 0.32
 * keeps its other tags, which say nothing, until its project is chosen. The web has the same rules
 * (logic/notes/noteProjects.ts): core/contracts/note-projects.json is what both have to do.
 */

/** What makes a tag call up a project; one with nothing but signs in its name is itself. */
private fun keyOf(name: String) = projectKey(name).ifEmpty { name.trim().lowercase() }

/** The one of [projects] a note of [space] is in: [chosen], or the first its [tags] call up. */
fun projectOfNote(space: SpaceId, chosen: ProjectId?, tags: List<String>, projects: List<Project>): Project? {
    if (chosen == null && tags.isEmpty()) return null
    val here = projects.filter { it.space == space }
    return here.firstOrNull { it.id == chosen } ?: tags.firstNotNullOfOrNull { tag -> here.firstOrNull { keyOf(it.name) == keyOf(tag) } }
}

/** Whether tag [tag] calls up one of [projects]: it is kept apart from a note's text, where no other tag is. */
fun callsUp(tag: String, projects: List<Project>): Boolean = keyOf(tag).let { key -> projects.any { keyOf(it.name) == key } }

/** A note's project, tags and text, as its project or its space is chosen. */
data class NotePlaces(val project: ProjectId?, val tags: List<String>, val body: String)

/** [places] in [project] alone: the tags kept apart from the text for others of [projects] go; what is written stays. */
fun inProject(places: NotePlaces, project: Project, projects: List<Project>): NotePlaces = outOfProjects(places, projects).copy(project = project.id)

/**
 * [places] in none of [projects]. Where the text calls one up, only the "#" goes, so that the sentence stays; on a line
 * of tags alone, the tag does.
 */
fun inNoProject(places: NotePlaces, projects: List<Project>): NotePlaces = NotePlaces(
    null, places.tags.filterNot { callsUp(it, projects) },
    noteTags(places.body).filter { callsUp(it, projects) }.fold(places.body, ::withoutHash),
)

/** [places] once the note leaves the space of [projects]: they stay there, and the text is as it was. */
fun outOfProjects(places: NotePlaces, projects: List<Project>): NotePlaces {
    val written = noteTags(places.body).mapTo(mutableSetOf(), ::keyOf)
    return places.copy(project = null, tags = places.tags.filter { keyOf(it) in written || !callsUp(it, projects) })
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
