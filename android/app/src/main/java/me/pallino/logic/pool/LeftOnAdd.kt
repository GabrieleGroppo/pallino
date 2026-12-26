package me.pallino.logic.pool

import kotlinx.coroutines.flow.first
import me.pallino.data.Note
import me.pallino.data.NoteId
import me.pallino.data.capture.CaptureDraft
import me.pallino.data.capture.CaptureDraftRepository
import me.pallino.data.notes.NoteRepository
import me.pallino.data.settings.SettingsRepository
import me.pallino.data.spaces.SpaceRepository
import me.pallino.logic.noteTitleFrom

/**
 * What was left unsaved on Add by a version that had that page: nothing opens it any more, so the note becomes one of
 * the notes and the task is given back, to go on with on the line. Once: then there is nothing left there.
 */
class LeftOnAdd(
    private val drafts: CaptureDraftRepository, private val notes: NoteRepository, private val spaces: SpaceRepository, private val settings: SettingsRepository,
) {
    /** [task] is what was being written of one, empty if nothing was; [note] the note made, if there was one. */
    data class Found(val task: String, val note: NoteId?)

    suspend operator fun invoke(): Found? {
        val left = drafts.read() ?: return null
        val now = settings.getSettings()
        val space = now.currentSpace ?: spaces.observeSpaces().first().firstOrNull()?.id
        val text = textOf(left)
        // the data was erased, and what was being written goes with it
        val found = if (!now.hasUser || space == null || left.isEmpty) null else Found(
            left.task.trim(),
            if (text.isEmpty()) null else notes.add(Note(NoteId.new(), space, noteTitleFrom(text), text, projectId = left.project)).id,
        )
        drafts.clear()
        return found
    }

    /** The note's text, led by the title an earlier version kept apart. */
    private fun textOf(left: CaptureDraft) =
        listOf(left.title.trim().let { if (it.isEmpty()) "" else "# $it" }, left.body.trim()).filter { it.isNotEmpty() }.joinToString("\n\n")
}
