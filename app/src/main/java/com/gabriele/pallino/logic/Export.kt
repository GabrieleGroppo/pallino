package com.gabriele.pallino.logic

import com.gabriele.pallino.logic.notes.BOLD_UNDERLINE
import com.gabriele.pallino.data.withPlainLineEnds
import com.gabriele.pallino.logic.notes.HIGHLIGHT
import com.gabriele.pallino.logic.notes.UNDERLINE
import com.gabriele.pallino.logic.notes.headingWords
import com.gabriele.pallino.logic.notes.replaceInProse
import com.gabriele.pallino.data.ImportedNote
import com.gabriele.pallino.data.NoteType
import com.gabriele.pallino.data.Note
import com.gabriele.pallino.data.ProjectId
import com.gabriele.pallino.data.Task
import com.gabriele.pallino.data.TaskId
import com.gabriele.pallino.logic.notes.withRefsAsTodos
import com.gabriele.pallino.logic.notes.hasAutoTitle
import com.gabriele.pallino.logic.bookmarks.BookmarkMarkdown
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import com.gabriele.pallino.logic.notes.imageFiles
import com.gabriele.pallino.logic.notes.IMAGE_DIR

/** The two ways a note leaves Pallino. */
enum class NoteFormat(val ext: String, val mime: String) {
    /** Plain Markdown for other apps: no front matter, no Pallino-only marks. */
    Markdown("md", "text/markdown"),
    /** Everything: front matter with title, project, tags and tasks, and the text as written. Imports back as it was. */
    Pallino("pallino", "application/octet-stream"),
}

/**
 * A note as a .pallino file: a front matter block, then the text exactly as written.
 *
 * ---
 * Title: Charity dinner – menu
 * Project: Charity dinner
 * Tags: dinner, rotaract
 * Tasks: Finalize charity dinner menu, Choose the vegetarian main
 * ---
 *
 * Tasks are the ones attached to the note; "Project" is there only for a note in a project, and "Type: list"
 * only for a list (a note without it is text).
 */
fun notePallino(note: Note, tasks: List<Task>, project: String? = null): String = buildString {
    val done = tasks.associate { it.id to it.done }
    val linked = if (note.isTemplate) emptyList() else tasks.filter { it.noteId == note.id }
    append("---\n")
    append("Title: ").append(note.title.replace('\n', ' ')).append('\n')
    if (note.type != NoteType.Note) append("Type: ").append(note.type.key).append('\n')
    if (project != null) append("Project: ").append(project.replace('\n', ' ')).append('\n')
    append("Tags: ").append(note.tags.joinToString(", ")).append('\n')
    append("Tasks: ").append(linked.joinToString(", ") { it.title }).append('\n')
    append("---\n\n")
    // a task's line is the to-do it stands for: the file may go to a phone without the task
    append(withRefsAsTodos(note.body, done::get).trim()).append('\n')
}

/**
 * A note as plain Markdown: its text without what only Pallino understands, and nothing else. A note has no title over
 * its text: its name is the file's ([noteFileName]), and read back from it ([parseNoteMarkdown]). A list has one, over
 * its items: "# Title" when it was written apart, not when it is taken from the items.
 */
fun noteMarkdown(note: Note, done: (TaskId) -> Boolean? = { null }): String {
    // a task's line is the to-do it stands for, ticked when the task is done
    val text = withRefsAsTodos(note.body, done).trim()
    val body = if (note.type == NoteType.Bookmark && BookmarkMarkdown.read(text) != null) {
        BookmarkMarkdown.withNotes(text, portableMarkdown(BookmarkMarkdown.notes(text)))
    } else portableMarkdown(text)
    val title = note.title.replace('\n', ' ').trim()
    val heading = note.type == NoteType.List && title.isNotEmpty() && !hasAutoTitle(note)
    return (if (heading) "# $title\n\n" else "") + body + "\n"
}

private val highlightRe = Regex(HIGHLIGHT)
private val underlineMarkRe = Regex("$BOLD_UNDERLINE|$UNDERLINE")

/**
 * Markdown other apps read the same way: ==highlight== and _underline_ keep only their text (elsewhere
 * there is no highlight, and _x_ would be italic), ___both___ stays bold. **bold**, *italic*, lists, to-dos, quotes and
 * headings stay.
 */
fun portableMarkdown(body: String): String = body
    .let { replaceInProse(it, highlightRe) { m -> m.removeSurrounding("==") } }
    // "_" in a web address ("…/a_b_") is part of it
    .let { replaceInProse(it, underlineMarkRe) { m -> m.substring(1, m.length - 1) } }

/** The note in the chosen format. */
fun noteExport(note: Note, tasks: List<Task>, project: String?, format: NoteFormat): String =
    if (format == NoteFormat.Pallino) notePallino(note, tasks, project)
    else noteMarkdown(note, tasks.associate { it.id to it.done }::get)

/** "Charity dinner – menu" → "charity-dinner-menu.md" (or .pallino). */
fun noteFileName(note: Note, format: NoteFormat = NoteFormat.Markdown): String {
    val slug = fileSlug(note.title).ifEmpty { "note-${note.id.value.take(8)}" }
    return "$slug.${format.ext}"
}

/** "Charity dinner – menu" → "charity-dinner-menu": a title as a file's name. */
private fun fileSlug(title: String) = title.lowercase()
    .replace(Regex("[^\\p{L}\\p{N}]+"), "-")
    .trim('-')
    .take(60)

/**
 * Every note as its own file in one zip archive; same-name files get the note id appended. The pictures they show go
 * in img/ next to them ([picture] gives their bytes), so any app that reads Markdown shows them too.
 */
fun notesZip(
    notes: List<Note>,
    tasks: List<Task>,
    format: NoteFormat = NoteFormat.Markdown,
    projectName: (ProjectId?) -> String? = { null },
    picture: (String) -> ByteArray? = { null },
): ByteArray {
    val out = ByteArrayOutputStream()
    ZipOutputStream(out).use { zip ->
        writePictures(zip, notes.flatMap { imageFiles(it.body) }.distinct(), picture)
        val used = mutableSetOf<String>()
        notes.forEach { n ->
            var name = noteFileName(n, format)
            if (name in used) name = name.removeSuffix(".${format.ext}") + "-${n.id.value.take(8)}.${format.ext}"
            used += name
            zip.putNextEntry(ZipEntry(name))
            zip.write(noteExport(n, tasks, projectName(n.projectId), format).toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
    }
    return out.toByteArray()
}

/** Files that hold a note: Markdown or Pallino. */
fun isNoteFile(name: String) = listOf(".md", ".markdown", ".txt", ".pallino").any { name.endsWith(it, ignoreCase = true) }

private val firstHeadingRe = Regex("^#\\s+(.+)")

/**
 * Reads back a note: a .pallino file (front matter with its name as title, project, tags and tasks), or any Markdown
 * file, whose text is kept whole: a note has no title over it, so a first "# heading" stays in the text, where it is
 * seen, and the name is taken from it and follows it; without one, the file's name ([fallbackTitle]). Old .md exports
 * had the front matter too, so it is read wherever it is there.
 */
fun parseNoteMarkdown(text: String, fallbackTitle: String = "Imported note"): ImportedNote {
    val lines = text.withPlainLineEnds().split('\n')
    var title: String? = null
    var tags = emptyList<String>()
    var tasks = emptyList<String>()
    var project: String? = null
    var type = NoteType.Note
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
                    "type" -> type = NoteType.of(v)
                    "tags" -> tags = v.split(',').map { it.trim().removePrefix("#") }.filter { it.isNotEmpty() }
                    "tasks" -> tasks = v.split(',').map { it.trim() }.filter { it.isNotEmpty() }
                }
            }
            bodyStart = end + 2
        }
    }
    val body = lines.drop(bodyStart).joinToString("\n").trim()
    if (title == null) {
        // no front matter: a leading "# Heading" names the note, and stays in its text, which the name then follows
        val heading = body.lineSequence().firstOrNull()?.let { firstHeadingRe.matchEntire(it) }?.groupValues?.get(1)?.let(::headingWords)?.trim()
        if (!heading.isNullOrEmpty()) title = autoTitle(NoteType.Note, body)
    }
    if (type == NoteType.Note && BookmarkMarkdown.read(body) != null) type = NoteType.Bookmark
    if (title == null && type == NoteType.Bookmark) title = BookmarkMarkdown.read(body)?.title
    // a file named after the title its text gives (a note exported without a heading) takes that title, and follows it
    if (title == null && fileSlug(fallbackTitle) == fileSlug(autoTitle(type, body))) title = autoTitle(type, body)
    return ImportedNote(title ?: fallbackTitle, tags, tasks, body, project, type)
}

/** [files] as img/<file> entries of [zip], those [picture] has. */
fun writePictures(zip: ZipOutputStream, files: List<String>, picture: (String) -> ByteArray?) {
    files.forEach { f ->
        val bytes = picture(f) ?: return@forEach
        zip.putNextEntry(ZipEntry("$IMAGE_DIR/$f"))
        zip.write(bytes)
        zip.closeEntry()
    }
}

/** A picture's entry in a zip: img/<hash>.<ext>, nothing else (a name can't climb out of the folder). */
private val pictureEntryRe = Regex("""(?:.*/)?$IMAGE_DIR/([0-9a-f]{64}\.(?:webp|png|jpe?g|gif))""")

/** A picture bigger than this in a zip isn't read. */
private const val MAX_PICTURE_BYTES = 30L * 1024 * 1024

/** The pictures in a zip's img/ folder, by file name. */
fun picturesFromZip(bytes: ByteArray): Map<String, ByteArray> {
    val out = mutableMapOf<String, ByteArray>()
    ZipInputStream(bytes.inputStream()).use { zip ->
        var entry = zip.nextEntry
        while (entry != null) {
            val name = pictureEntryRe.matchEntire(entry.name)?.groupValues?.get(1)
            if (!entry.isDirectory && name != null) {
                // read with a cap: an entry can say less than it holds
                val read = ByteArrayOutputStream()
                val buffer = ByteArray(64 * 1024)
                while (read.size() <= MAX_PICTURE_BYTES) {
                    val n = zip.read(buffer)
                    if (n < 0) break
                    read.write(buffer, 0, n)
                }
                if (read.size() <= MAX_PICTURE_BYTES) out[name] = read.toByteArray()
            }
            entry = zip.nextEntry
        }
    }
    return out
}

/** Every note file in a zip (like the ones "Export all notes" writes). */
fun notesFromZip(bytes: ByteArray): List<ImportedNote> {
    val out = mutableListOf<ImportedNote>()
    ZipInputStream(bytes.inputStream()).use { zip ->
        var entry = zip.nextEntry
        while (entry != null) {
            if (!entry.isDirectory && isNoteFile(entry.name)) {
                val name = entry.name.substringAfterLast('/').substringBeforeLast('.').replace('-', ' ').replaceFirstChar { it.uppercase() }
                out += parseNoteMarkdown(zip.readBytes().toString(Charsets.UTF_8), name)
            }
            entry = zip.nextEntry
        }
    }
    return out
}
