package com.gabriele.pallino.data.bookmarks

/** Fetches public HTML metadata, main-safe. null means no preview is available; the URL can still be saved. */
fun interface BookmarkPreviewRepository {
    suspend fun preview(url: String): BookmarkPreview?
}
