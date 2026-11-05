package com.gabriele.pallino.logic.bookmarks

import com.gabriele.pallino.data.bookmarks.SharedBookmark

/** Browsers share a URL, other apps often share a sentence containing it. Keep the surrounding text as notes. */
fun sharedBookmark(text: String, subject: String = ""): SharedBookmark {
    val content = text.trim()
    val matches = Regex("""(?i)(?:https?://|www\.)[^\s<>"“”]+""").findAll(content)
    for (match in matches) {
        var candidate = match.value.trimEnd('.', ',', ';', '!')
        // Punctuation enclosing the link belongs to the sentence; balanced Wikipedia-style paths stay intact.
        for ((open, close) in listOf('(' to ')', '[' to ']', '{' to '}')) {
            while (candidate.endsWith(close) && candidate.count { it == close } > candidate.count { it == open }) candidate = candidate.dropLast(1)
        }
        val url = BookmarkMarkdown.url(candidate) ?: continue
        val notes = if (content == candidate) "" else content
        return SharedBookmark(url, subject.trim().takeUnless { it == url || it == candidate }.orEmpty(), notes)
    }
    // Also accept a bare hostname when the whole shared text is the address.
    val bare = content.takeIf { '.' in it && !it.any(Char::isWhitespace) }?.let(BookmarkMarkdown::url)
    return SharedBookmark(bare.orEmpty(), subject.trim(), if (bare == null) content else "")
}
