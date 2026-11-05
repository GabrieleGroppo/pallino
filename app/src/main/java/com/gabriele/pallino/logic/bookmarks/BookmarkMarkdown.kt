package com.gabriele.pallino.logic.bookmarks

import com.gabriele.pallino.data.bookmarks.BookmarkPreview
import java.net.URI

/** Ordinary Markdown: the link title "bookmark" also identifies bookmarks when importing a .md file. */
object BookmarkMarkdown {
    private val link = Regex("""^\[((?:\\.|[^\]\\])*)]\(<([^>]+)> "bookmark"\)$""")
    private val image = Regex("""^!\[Preview]\(<([^>]+)>\)$""")

    /** An absolute HTTP(S) URL, adding HTTPS when only a host was pasted. Other schemes aren't bookmarks. */
    fun url(text: String): String? = runCatching {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() || it in "<>\"" }) return null
        val uri = URI(if ("://" in trimmed) trimmed else "https://$trimmed")
        if (uri.scheme.lowercase() !in setOf("http", "https") || uri.host.isNullOrBlank() || uri.rawUserInfo != null) null
        else uri.toASCIIString()
    }.getOrNull()

    fun write(preview: BookmarkPreview, notes: String = ""): String = buildString {
        require(url(preview.url) != null)
        append('[').append(escape(preview.title.ifBlank { preview.url })).append("](<").append(preview.url).append("> \"bookmark\")")
        preview.imageUrl?.takeIf { url(it) != null }?.let { append("\n\n![Preview](<").append(it).append(">)") }
        if (preview.description.isNotBlank()) append("\n\n> ").append(escape(preview.description))
        if (notes.isNotBlank()) append("\n\n").append(notes.trim())
    }

    fun read(body: String): BookmarkPreview? {
        val paragraphs = body.trim().split(Regex("\\n[ \\t]*\\n"))
        val match = link.matchEntire(paragraphs.firstOrNull().orEmpty()) ?: return null
        val target = url(match.groupValues[2]) ?: return null
        val picture = paragraphs.getOrNull(1)?.let { image.matchEntire(it)?.groupValues?.get(1) }?.let(::url)
        val description = paragraphs.getOrNull(if (picture != null) 2 else 1)?.takeIf { it.startsWith("> ") }?.removePrefix("> ").orEmpty()
        return BookmarkPreview(target, unescape(match.groupValues[1]), unescape(description), picture)
    }

    /** Personal Markdown after the generated link, image and description, shown with the usual note renderer. */
    fun notes(body: String): String {
        return body.substring(notesOffset(body))
    }

    /** Character offset, preserving blank lines and indentation so note to-dos keep their original line numbers. */
    fun notesOffset(body: String): Int {
        if (read(body) == null) return 0
        val paragraphs = body.trim().split(Regex("\\n[ \\t]*\\n"))
        var skip = 1
        if (paragraphs.getOrNull(skip)?.let(image::matches) == true) skip++
        if (paragraphs.getOrNull(skip)?.startsWith("> ") == true) skip++
        val leading = body.indexOfFirst { !it.isWhitespace() }.coerceAtLeast(0)
        val separator = Regex("\\n[ \\t]*\\n").findAll(body.substring(leading)).drop(skip - 1).firstOrNull()
        return if (separator == null) body.length else leading + separator.range.last + 1
    }

    fun withNotes(body: String, notes: String): String {
        val offset = notesOffset(body)
        val prefix = body.take(offset)
        return prefix + (if (offset == body.length && notes.isNotBlank()) "\n\n" else "") + notes
    }

    private fun escape(text: String): String = text.replace(Regex("\\s+"), " ").trim()
        .replace(Regex("""[\\\[\]*_`<>#!]""")) { "\\${it.value}" }
    private fun unescape(text: String): String = text.replace(Regex("""\\([\\\[\]*_`<>#!])"""), "$1")
}
