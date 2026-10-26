package com.gabriele.taskapp.logic

import com.gabriele.taskapp.data.Note
import com.gabriele.taskapp.data.Task
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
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
 * Tasks are the ones attached to the note; the body is the note's text as written.
 */
fun noteMarkdown(note: Note, tasks: List<Task>): String = buildString {
    val linked = tasks.filter { it.noteId == note.id }
    append("---\n")
    append("Title: ").append(note.title.replace('\n', ' ')).append('\n')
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
fun notesZip(notes: List<Note>, tasks: List<Task>): ByteArray {
    val out = ByteArrayOutputStream()
    ZipOutputStream(out).use { zip ->
        val used = mutableSetOf<String>()
        notes.forEach { n ->
            var name = noteFileName(n)
            if (name in used) name = name.removeSuffix(".md") + "-${n.id.take(8)}.md"
            used += name
            zip.putNextEntry(ZipEntry(name))
            zip.write(noteMarkdown(n, tasks).toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
    }
    return out.toByteArray()
}
