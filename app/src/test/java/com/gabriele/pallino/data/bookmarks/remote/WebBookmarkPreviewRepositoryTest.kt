package com.gabriele.pallino.data.bookmarks.remote

import org.jsoup.Jsoup
import org.junit.Assert.*
import org.junit.Test

class WebBookmarkPreviewRepositoryTest {
    @Test fun openGraphWinsAndRelativeImagesUseTheFinalPageAddress() {
        val html = """<title>Fallback</title>
            <meta content='A &amp; B' property='og:title'>
            <meta name='description' content='Fallback description'>
            <meta property='og:description' content='The web preview'>
            <meta property='og:image' content='../photos/cover.jpg'>"""
        val page = WebBookmarkPreviewRepository.metadata(Jsoup.parse(html, "https://example.org/articles/page"), "https://short.example/#section")
        assertEquals("https://short.example/#section", page.url)
        assertEquals("A & B", page.title)
        assertEquals("The web preview", page.description)
        assertEquals("https://example.org/photos/cover.jpg", page.imageUrl)
    }

    @Test fun titleDescriptionAndTwitterAreFallbacksAndNonWebImagesAreIgnored() {
        val page = WebBookmarkPreviewRepository.metadata(Jsoup.parse("""<title>Page</title>
            <meta name='description' content='Description'><meta name='twitter:image' content='//example.org/a.png'>""", "https://example.org"), "https://example.org")
        assertEquals("Page", page.title)
        assertEquals("Description", page.description)
        assertEquals("https://example.org/a.png", page.imageUrl)
        val missing = WebBookmarkPreviewRepository.metadata(Jsoup.parse("<meta property='og:image' content='data:image/png;base64,aaaa'>", "https://example.org"), "https://example.org")
        assertNull(missing.imageUrl)
        assertEquals("example.org", missing.title)
    }
}
