package com.gabriele.pallino.logic.bookmarks

import org.junit.Assert.*
import org.junit.Test

class SharedBookmarkTextTest {
    @Test fun aBrowserShareUsesItsSubjectAndPreservesQueryAndFragment() {
        val result = sharedBookmark("https://example.org/page?a=1&b=2#read", "A page")
        assertEquals("https://example.org/page?a=1&b=2#read", result.url)
        assertEquals("A page", result.title)
        assertEquals("", result.notes)
    }

    @Test fun proseAndMultipleLinksRemainAvailableAsNotes() {
        val text = "Read (https://example.org/page). Also https://other.org/"
        val result = sharedBookmark(text)
        assertEquals("https://example.org/page", result.url)
        assertEquals(text, result.notes)
        assertEquals("https://en.wikipedia.org/wiki/Android_(operating_system)",
            sharedBookmark("https://en.wikipedia.org/wiki/Android_(operating_system)").url)
    }

    @Test fun nonWebTextDoesNotBecomeAnAccidentalHostname() {
        listOf("Hello", "No links here", "file:///private/file.txt", "javascript:alert(1)", "").forEach {
            assertEquals("", sharedBookmark(it).url)
            assertEquals(it, sharedBookmark(it).notes)
        }
        assertEquals("https://example.org", sharedBookmark("example.org").url)
        assertEquals("https://www.example.org/path", sharedBookmark("www.example.org/path").url)
        assertEquals("", sharedBookmark("https://example.org", "https://example.org").title)
    }
}
