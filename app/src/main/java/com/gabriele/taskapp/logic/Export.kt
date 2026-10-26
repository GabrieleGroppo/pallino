package com.gabriele.taskapp.logic

import com.gabriele.taskapp.data.ImportedNote
import com.gabriele.taskapp.data.Note
import com.gabriele.taskapp.data.Task
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * A note as a Markdown file with a front matter block:
 *
 * ---
 * Title: Charity dinner – menu
 * Tags: dinner, rotaract
 * Tasks: Finalize charity dinner menu, Choose the vegetarian main
 * ---
 *
 * Tasks are the ones attached to the note; the body is the note's text as written. A note in a project
 * also gets a "Project: Charity dinner" line.
 */
fun noteMarkdown(note: Note, tasks: List<Task>, project: String? = null): String = buildString {
    val linked = tasks.filter { it.noteId == note.id }
    append("---\n")
    append("Title: ").append(note.title.replace('\n', ' ')).append('\n')
    if (project != null) append("Project: ").append(project.replace('\n', ' ')).append('\n')
    append("Tags: ").append(note.tags.joinToString(", ")).append('\n')
    append("Tasks: ").append(linked.joinToString(", ") { it.title }).append('\n')
    append("---\n\n")
    append(note.body.trim()).append('\n')
}

/** "Charity dinner – menu" → "charity-dinner-menu.md". */
fun noteFileName(note: Note): String {
    val slug = note.title.lowercase()
        .replace(Regex("[^\\p{L}\\p{N}]+"), "-")
        .trim('-')
        .take(60)
        .ifEmpty { "note-${note.id.take(8)}" }
    return "$slug.md"
}

/** Every note as its own .md file in one zip archive; same-name files get the note id appended. */
fun notesZip(notes: List<Note>, tasks: List<Task>, projectName: (String?) -> String? = { null }): ByteArray {
    val out = ByteArrayOutputStream()
    ZipOutputStream(out).use { zip ->
        val used = mutableSetOf<String>()
        notes.forEach { n ->
            var name = noteFileName(n)
            if (name in used) name = name.removeSuffix(".md") + "-${n.id.take(8)}.md"
            used += name
            zip.putNextEntry(ZipEntry(name))
            zip.write(noteMarkdown(n, tasks, projectName(n.projectId)).toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
    }
    return out.toByteArray()
}

/**
 * Reads back a note written by [noteMarkdown] (or any Markdown file): the front matter gives title, tags and
 * tasks; without it the first heading, or [fallbackTitle], is the title.
 */
fun parseNoteMarkdown(text: String, fallbackTitle: String = "Imported note"): ImportedNote {
    val lines = text.replace("\r\n", "\n").split('\n')
    var title: String? = null
    var tags = emptyList<String>()
    var tasks = emptyList<String>()
    var project: String? = null
    var bodyStart = 0
    if (lines.firstOrNull()?.trim() == "---") {
        val end = lines.drop(1).indexOfFirst { it.trim() == "---" }
        if (end >= 0) {
            lines.subList(1, end + 1).forEach { l ->
                val k = l.substringBefore(':').trim().lowercase()
                val v = l.substringAfter(':', "").trim()
                when (k) {
                    "title" -> title = v.ifEmpty { null }
                    "project" -> project = v.ifEmpty { null }
                    "tags" -> tags = v.split(',').map { it.trim().removePrefix("#") }.filter { it.isNotEmpty() }
                    "tasks" -> tasks = v.split(',').map { it.trim() }.filter { it.isNotEmpty() }
                }
            }
            bodyStart = end + 2
        }
    }
    var body = lines.drop(bodyStart).joinToString("\n").trim()
    if (title == null) {
        // no front matter: a leading "# Heading" becomes the title
        val first = body.lineSequence().firstOrNull()
        if (first != null && Regex("^#\\s+.+").matches(first)) {
            title = first.removePrefix("#").trim()
            body = body.lines().drop(1).joinToString("\n").trim()
        }
    }
    return ImportedNote(title ?: fallbackTitle, tags, tasks, body, project)
}

/** Every .md file in a zip (like the one "Export all notes" writes). */
fun notesFromZip(bytes: ByteArray): List<ImportedNote> {
    val out = mutableListOf<ImportedNote>()
    ZipInputStream(bytes.inputStream()).use { zip ->
        var entry = zip.nextEntry
        while (entry != null) {
            if (!entry.isDirectory && entry.name.endsWith(".md", ignoreCase = true)) {
                val name = entry.name.substringAfterLast('/').removeSuffix(".md").replace('-', ' ').replaceFirstChar { it.uppercase() }
                out += parseNoteMarkdown(zip.readBytes().toString(Charsets.UTF_8), name)
            }
            entry = zip.nextEntry
        }
    }
    return out
}
