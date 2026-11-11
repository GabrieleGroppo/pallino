package com.gabriele.pallino.logic.bookmarks

import com.gabriele.pallino.data.bookmarks.BookmarkPreview
import java.net.URI

// compiled once, not at every call
private val SPACES = Regex("\\s+")
private val MARKDOWN_SIGN = Regex("""[\\\[\]*_`<>#!&=~|]""")
private val ESCAPED = Regex("""\\([!-/:-@\[-`{-~])""")


/**
 * A bookmark's body, ordinary Markdown: a paragraph the app writes with what the site says, then the user's notes after
 * a blank line.
 *
 *     [The page's title](<https://example.org/page> "bookmark")
 *     ![Preview](<https://example.org/photo.jpg>)
 *     > The page's description
 *
 *     The notes…
 *
 * The picture and the description are there only when the site has them, on the lines right under the link: a quote
 * the notes start with, after the blank line, stays the user's. The link's title "bookmark" tells a bookmark apart,
 * also in a .md file. What the site wrote is escaped, so no #tag, &project, style or callout comes from it.
 */
object BookmarkMarkdown {
    private val link = Regex("""^\[((?:\\.|[^\]\\])*)]\(<([^>]+)> "bookmark"\)$""")
    private val image = Regex("""^!\[Preview]\(<([^>]+)>\)$""")
    private val description = Regex("""^> (.*)$""")

    /**
     * An absolute HTTP(S) URL, adding HTTPS when only an address with a dot in its name was written ("example.org/a",
     * not "goo"). Other schemes aren't bookmarks.
     */
    fun url(text: String): String? = runCatching {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() || it in "<>\"" }) return null
        val scheme = "://" in trimmed
        val uri = URI(if (scheme) trimmed else "https://$trimmed")
        when {
            uri.scheme.lowercase() !in setOf("http", "https") || uri.host.isNullOrBlank() || uri.rawUserInfo != null -> null
            !scheme && '.' !in uri.host.trim('.') -> null
            else -> uri.toASCIIString()
        }
    }.getOrNull()

    /**
     * Whether [url] looks written to its end, for a preview nobody tapped for (a link pasted, the address left): a name
     * with a dot and an ending of two characters or more ("example.org", not "https://goo" or "example.c").
     */
    fun looksComplete(url: String): Boolean {
        val host = runCatching { URI(url).host }.getOrNull()?.trimEnd('.') ?: return false
        val ending = host.substringAfterLast('.', "")
        return ending.length >= 2 && ending.all { it.isLetterOrDigit() || it == '-' }
    }

    fun write(preview: BookmarkPreview, notes: String = ""): String = buildString {
        require(url(preview.url) != null)
        append('[').append(escape(preview.title.ifBlank { preview.url })).append("](<").append(preview.url).append("> \"bookmark\")")
        preview.imageUrl?.takeIf { url(it) != null }?.let { append("\n![Preview](<").append(it).append(">)") }
        if (preview.description.isNotBlank()) append("\n> ").append(escape(preview.description))
        if (notes.isNotBlank()) append("\n\n").append(notes.trimEnd().trimStart('\n', '\r'))
    }

    /** What the site said, or null when [body] doesn't start with a bookmark's link. */
    fun read(body: String): BookmarkPreview? = header(body)?.preview

    /** The user's Markdown after the site's paragraph; all of [body] when it isn't a bookmark's. */
    fun notes(body: String): String = body.substring(notesOffset(body))

    /** Where the notes start in [body], so that their lines (a to-do's, which a tap ticks) keep their numbers. */
    fun notesOffset(body: String): Int {
        val head = header(body) ?: return 0
        val lines = body.split('\n')
        // the blank line after the site's paragraph is its own; the notes can also start right under it
        val first = if (lines.getOrNull(head.end)?.isBlank() == true) head.end + 1 else head.end
        return if (first >= lines.size) body.length else lines.take(first).sumOf { it.length + 1 }
    }

    /** The line of [body] the notes start on (0 when it isn't a bookmark's). */
    fun notesLine(body: String): Int = body.take(notesOffset(body)).count { it == '\n' }

    /** [body] with [notes] in place of its notes, a blank line after the site's paragraph. */
    fun withNotes(body: String, notes: String): String {
        val head = header(body) ?: return notes
        val site = body.split('\n').take(head.end).joinToString("\n").trimEnd()
        return if (notes.isBlank()) site else site + "\n\n" + notes
    }

    /** The site's paragraph: what it says, and the line after its last one. */
    private class Header(val preview: BookmarkPreview, val end: Int)

    private fun header(body: String): Header? {
        val lines = body.split('\n')
        var i = lines.indexOfFirst { it.isNotBlank() }
        if (i < 0) return null
        val match = link.matchEntire(lines[i].trim()) ?: return null
        val target = url(match.groupValues[2]) ?: return null
        i++
        val picture = lines.getOrNull(i)?.trim()?.let { image.matchEntire(it) }?.groupValues?.get(1)?.let(::url)
        if (picture != null) i++
        val words = lines.getOrNull(i)?.trimEnd()?.let { description.matchEntire(it) }?.groupValues?.get(1)
        if (words != null) i++
        return Header(BookmarkPreview(target, unescape(match.groupValues[1]), unescape(words.orEmpty()), picture), i)
    }

    /** One line, its marks written as themselves: [ ] * _ ` < > # ! & = ~ | and \. */
    private fun escape(text: String): String = text.replace(SPACES, " ").trim()
        .replace(MARKDOWN_SIGN) { "\\${it.value}" }

    /** Any mark escaped by a "\", as Markdown reads it. */
    private fun unescape(text: String): String = text.replace(ESCAPED, "$1")
}
