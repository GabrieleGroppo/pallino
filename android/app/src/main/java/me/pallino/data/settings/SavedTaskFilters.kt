package me.pallino.data.settings

import java.util.UUID
import me.pallino.data.tasks.TaskStatus
import me.pallino.logic.DayFilter
import me.pallino.logic.NO_PRIORITY
import me.pallino.logic.TaskFilters
import org.json.JSONArray
import org.json.JSONObject

/** A set of the tasks' filters kept under a [name]. The space and the project aren't in it: those shown stay. */
data class SavedTaskFilter(val name: String, val filters: TaskFilters, val id: String = UUID.randomUUID().toString())

/** The filters kept for the tasks, in the order they were made; a name is there once, whatever its case, as with [SavedNoteFilters]. */
data class SavedTaskFilters(val all: List<SavedTaskFilter> = emptyList()) {
    /**
     * With [filter], in the place of the one with its id or else of the one with its name, or at [at] when it is new. A
     * blank name, or nothing to filter by, changes nothing.
     */
    fun with(filter: SavedTaskFilter, at: Int = all.size): SavedTaskFilters {
        val kept = filter.copy(name = filter.name.trim(), filters = filter.filters.copy(project = null, hideDone = true))
        if (kept.name.isEmpty() || !kept.filters.any) return this
        val same = all.indexOfFirst { it.id == kept.id }.takeIf { it >= 0 } ?: all.indexOfFirst { it.name.equals(kept.name, ignoreCase = true) }
        val next = all.toMutableList()
        if (same >= 0) next[same] = kept else next.add(at.coerceIn(0, all.size), kept)
        return SavedTaskFilters(next.filter { it === kept || !it.name.equals(kept.name, ignoreCase = true) })
    }

    fun without(id: String): SavedTaskFilters = SavedTaskFilters(all.filter { it.id != id })

    /** As saved: what is any is left out, and a task for nobody is for an empty name. */
    fun encode(): String = JSONArray(
        all.map { (name, f, id) ->
            JSONObject().put("id", id).put("name", name).put("day", f.day.name).put("prio", f.prio).putOpt("who", f.who).putOpt("status", f.status?.name)
        },
    ).toString()

    companion object {
        /** What [encode] wrote; a choice this version doesn't know counts as any, and a filter with nothing left to filter by is left out. */
        fun read(text: String?): SavedTaskFilters = runCatching {
            val array = JSONArray(text.orEmpty())
            (0 until array.length()).mapNotNull(array::optJSONObject).fold(SavedTaskFilters()) { read, o ->
                val filters = TaskFilters(
                    prio = o.optInt("prio").takeIf { it in 0..NO_PRIORITY } ?: 0, who = if (o.has("who")) o.optString("who") else null,
                    day = DayFilter.entries.firstOrNull { it.name == o.optString("day") } ?: DayFilter.Any,
                    status = TaskStatus.entries.firstOrNull { it.name == o.optString("status") && it != TaskStatus.Done },
                )
                read.with(SavedTaskFilter(o.optString("name"), filters, o.optString("id").ifEmpty { UUID.randomUUID().toString() }))
            }
        }.getOrDefault(SavedTaskFilters())
    }
}
