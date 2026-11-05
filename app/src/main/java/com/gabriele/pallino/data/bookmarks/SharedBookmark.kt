package com.gabriele.pallino.data.bookmarks

/** Text shared by another app, ready for the bookmark editor; an empty URL needs user input. */
data class SharedBookmark(val url: String = "", val title: String = "", val notes: String = "")
