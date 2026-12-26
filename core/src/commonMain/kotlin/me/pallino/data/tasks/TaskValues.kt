package me.pallino.data.tasks

const val MAX_DURATION_MINUTES = 24 * 60
const val MAX_TAGS = 3
const val ME = "me"

/** Preserve the first spelling of each tag. */
fun capTags(tags: List<String>): List<String> = tags.distinctBy { it.lowercase() }.take(MAX_TAGS)
