package me.pallino.data.settings

import me.pallino.logic.NoteContent
import me.pallino.logic.NoteFilters
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** A set of Notes' filters kept under a [name]. The space and the project aren't in it: those shown stay. */
data class SavedNoteFilter(val name: String, val filters: NoteFilters, val id: String = UUID.randomUUID().toString())

/** The filters kept for Notes, in the order they were made; a name is there once, whatever its case. */
data class SavedNoteFilters(val all: List<SavedNoteFilter> = emptyList()) {
    /**
     * With [filter], in the place of the one with its id or else of the one with its name, or at [at] when it is new. A
     * blank name changes nothing.
     */
    fun with(filter: SavedNoteFilter, at: Int = all.size): SavedNoteFilters {
        val kept = filter.copy(name = filter.name.trim(), filters = filter.filters.copy(project = null))
        if (kept.name.isEmpty()) return this
        val same = all.indexOfFirst { it.id == kept.id }.takeIf { it >= 0 } ?: all.indexOfFirst { it.name.equals(kept.name, ignoreCase = true) }
        val next = all.toMutableList()
        if (same >= 0) next[same] = kept else next.add(at.coerceIn(0, all.size), kept)
        return SavedNoteFilters(next.filter { it === kept || !it.name.equals(kept.name, ignoreCase = true) })
    }

    fun without(id: String): SavedNoteFilters = SavedNoteFilters(all.filter { it.id != id })

    /** As saved: a tag that is any is left out, "no tags" is an empty one. */
    fun encode(): String = JSONArray(all.map { f -> encodeFilters(f.filters).put("id", f.id).put("name", f.name) }).toString()

    companion object {
        /**
         * What [encode] wrote; a filter that can't be read is left out, a choice this version doesn't know counts as any.
         * One with nothing left to filter by (it was for pinned notes only) is left out too.
         */
        fun read(text: String?): SavedNoteFilters = runCatching {
            val array = JSONArray(text.orEmpty())
            (0 until array.length()).mapNotNull(array::optJSONObject).fold(SavedNoteFilters()) { read, o ->
                val filters = decodeFilters(o)
                if (!filters.any) return@fold read
                val id = o.optString("id").ifEmpty { UUID.randomUUID().toString() }
                read.with(SavedNoteFilter(o.optString("name"), filters, id))
            }
        }.getOrDefault(SavedNoteFilters())

        /** [filters] without the project, as a filter is kept: a tag that is any is left out, "no tags" is an empty one. */
        fun encodeFilters(filters: NoteFilters): JSONObject = JSONObject()
            .putOpt("tag", filters.tag).put("content", filters.content.name)

        /**
         * What [encodeFilters] wrote; a choice this version doesn't know counts as any. The "kind" earlier versions wrote
         * (text notes or bookmarks) and their "pin" aren't read: every note is a note, and none is pinned.
         */
        fun decodeFilters(o: JSONObject): NoteFilters = NoteFilters(
            tag = if (o.has("tag")) o.optString("tag") else null,
            content = NoteContent.entries.firstOrNull { it.name == o.optString("content") } ?: NoteContent.Any,
        )
    }
}
