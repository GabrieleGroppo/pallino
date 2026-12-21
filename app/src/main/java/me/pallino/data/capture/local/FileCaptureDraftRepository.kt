package me.pallino.data.capture.local

import android.util.AtomicFile
import me.pallino.data.ProjectId
import me.pallino.data.capture.CaptureDraft
import me.pallino.data.capture.CaptureDraftRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException

/**
 * The draft as JSON in [file], under Android's noBackupFilesDir: unfinished words don't go to a phone's backups. A draft
 * is a help, not the user's data, so a failure to write it stays here and costs at most the last words.
 */
class FileCaptureDraftRepository(file: File, private val io: CoroutineDispatcher = Dispatchers.IO) : CaptureDraftRepository {
    private val stored = AtomicFile(file)

    override suspend fun read(): CaptureDraft? = withContext(io) {
        runCatching { parse(JSONObject(stored.readFully().decodeToString())) }.getOrNull()
    }

    override suspend fun write(draft: CaptureDraft) = withContext(io) {
        val out = try {
            stored.startWrite()
        } catch (_: IOException) {
            return@withContext
        }
        try {
            out.write(json(draft).toString().encodeToByteArray())
            stored.finishWrite(out)
        } catch (_: IOException) {
            stored.failWrite(out)
        }
    }

    override suspend fun clear() = withContext(io) { stored.delete() }

    private fun json(d: CaptureDraft) = JSONObject()
        .put(VERSION, CURRENT).put(IS_NOTE, d.isNote).put(TASK, d.task).put(TITLE, d.title).put(BODY, d.body)
        .put(PROJECT, d.project?.value.orEmpty())

    /**
     * A draft from a later version, which this one can't be sure to read, is left out. What earlier versions wrote of
     * a list or a bookmark ("isList", "list", "listTitle", "isBookmark", "bookmarkUrl") isn't read any more.
     */
    private fun parse(j: JSONObject): CaptureDraft? = if (j.optInt(VERSION) != CURRENT) null else CaptureDraft(
        j.optBoolean(IS_NOTE), j.optString(TASK), j.optString(TITLE), j.optString(BODY),
        j.optString(PROJECT).takeIf { it.isNotEmpty() }?.let(::ProjectId),
    )

    private companion object {
        const val CURRENT = 1
        const val VERSION = "version"
        const val IS_NOTE = "isNote"
        const val TASK = "task"
        const val TITLE = "title"
        const val BODY = "body"
        const val PROJECT = "project"
    }
}
