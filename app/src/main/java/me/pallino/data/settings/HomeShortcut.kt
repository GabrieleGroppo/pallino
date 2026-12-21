package me.pallino.data.settings

import me.pallino.data.NoteId
import me.pallino.data.ProjectId
import me.pallino.data.SpaceId
import org.json.JSONArray
import org.json.JSONObject

/**
 * Something the user opens often, on Home a tap away ([AppSettings.homeShortcuts]). One whose note, project or space
 * isn't there (deleted, or in the trash) stays saved, and is back with it.
 */
sealed interface HomeShortcut {
    data class Note(val id: NoteId) : HomeShortcut

    /** A project, wherever it is moved: its tasks, or its [notes]. */
    data class Project(val id: ProjectId, val notes: Boolean) : HomeShortcut

    /** A space, or only what is in none of its projects ([loose]): its tasks, or its [notes]. */
    data class Space(val id: SpaceId, val notes: Boolean, val loose: Boolean = false) : HomeShortcut

    companion object {
        fun encode(shortcuts: List<HomeShortcut>): String = JSONArray(
            shortcuts.map { s ->
                when (s) {
                    is Note -> JSONObject().put("note", s.id.value)
                    is Project -> JSONObject().put("project", s.id.value).put("notes", s.notes)
                    is Space -> JSONObject().put("space", s.id.value).put("notes", s.notes).put("loose", s.loose)
                }
            },
        ).toString()

        /** What [encode] wrote, each once; a kind this version doesn't know is left out. */
        fun read(saved: String?): List<HomeShortcut> = runCatching {
            val array = JSONArray(saved ?: "[]")
            (0 until array.length()).mapNotNull(array::optJSONObject).mapNotNull { o ->
                fun id(key: String) = o.optString(key).takeIf(String::isNotEmpty)
                val notes = o.optBoolean("notes")
                id("note")?.let { Note(NoteId(it)) }
                    ?: id("project")?.let { Project(ProjectId(it), notes) }
                    ?: id("space")?.let { Space(SpaceId(it), notes, o.optBoolean("loose")) }
            }.distinct()
        }.getOrDefault(emptyList())
    }
}
