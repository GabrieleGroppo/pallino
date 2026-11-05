package com.gabriele.pallino.data.bookmarks

/** A web page's public metadata. The URL is the one the user chose, including its fragment. */
data class BookmarkPreview(
    val url: String,
    val title: String,
    val description: String = "",
    val imageUrl: String? = null,
)
