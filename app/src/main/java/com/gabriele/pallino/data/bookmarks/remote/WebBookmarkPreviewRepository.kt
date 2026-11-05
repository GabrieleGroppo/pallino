package com.gabriele.pallino.data.bookmarks.remote

import com.gabriele.pallino.data.bookmarks.BookmarkPreview
import com.gabriele.pallino.data.bookmarks.BookmarkPreviewRepository
import com.gabriele.pallino.logic.bookmarks.BookmarkMarkdown
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.io.IOException

class WebBookmarkPreviewRepository(private val io: CoroutineDispatcher = Dispatchers.IO) : BookmarkPreviewRepository {
    override suspend fun preview(url: String): BookmarkPreview? = withContext(io) {
        val target = BookmarkMarkdown.url(url) ?: return@withContext null
        try {
            val page = Jsoup.connect(target).userAgent("Mozilla/5.0 (compatible; Pallino bookmark preview)")
                .timeout(10_000).maxBodySize(512 * 1024).get()
            ensureActive()
            metadata(page, target)
        } catch (_: IOException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    companion object {
        /** Kept separate from the request so malformed HTML, entities and relative image URLs are testable. */
        internal fun metadata(page: Document, url: String): BookmarkPreview {
            fun meta(vararg keys: String): String = keys.firstNotNullOfOrNull { key ->
                page.select("meta").firstOrNull { it.attr("property").equals(key, true) || it.attr("name").equals(key, true) }
                    ?.attr("content")?.trim()?.takeIf { it.isNotEmpty() }
            }.orEmpty()
            val image = meta("og:image:secure_url", "og:image", "twitter:image")
                .takeIf { it.isNotEmpty() }?.let { runCatching { java.net.URI(page.baseUri()).resolve(it).toString() }.getOrNull() }
                ?.let(BookmarkMarkdown::url)
            return BookmarkPreview(
                url, meta("og:title", "twitter:title").ifBlank { page.title() }.ifBlank { java.net.URI(url).host }.take(300),
                meta("og:description", "twitter:description", "description").take(1000), image,
            )
        }
    }
}
