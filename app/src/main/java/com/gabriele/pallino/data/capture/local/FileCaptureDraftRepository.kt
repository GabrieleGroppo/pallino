package com.gabriele.pallino.data.capture.local

import android.util.AtomicFile
import com.gabriele.pallino.data.ProjectId
import com.gabriele.pallino.data.capture.CaptureDraft
import com.gabriele.pallino.data.capture.CaptureDraftRepository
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
        .put(VERSION, CURRENT).put(IS_NOTE, d.isNote).put(IS_LIST, d.isList).put(IS_BOOKMARK, d.isBookmark)
        .put(TASK, d.task).put(TITLE, d.title).put(BODY, d.body).put(LIST, d.list).put(URL, d.bookmarkUrl)
        .put(PROJECT, d.project?.value.orEmpty()).put(LIST_TITLE, d.listTitle)

    /** A draft from a later version, which this one can't be sure to read, is left out. */
    private fun parse(j: JSONObject): CaptureDraft? = if (j.optInt(VERSION) != CURRENT) null else CaptureDraft(
        j.optBoolean(IS_NOTE), j.optBoolean(IS_LIST), j.optBoolean(IS_BOOKMARK),
        j.optString(TASK), j.optString(TITLE), j.optString(BODY), j.optString(LIST), j.optString(URL),
        j.optString(PROJECT).takeIf { it.isNotEmpty() }?.let(::ProjectId), j.optString(LIST_TITLE),
    )

    private companion object {
        const val CURRENT = 1
        const val VERSION = "version"
        const val IS_NOTE = "isNote"
        const val IS_LIST = "isList"
        const val IS_BOOKMARK = "isBookmark"
        const val TASK = "task"
        const val TITLE = "title"
        const val BODY = "body"
        const val LIST = "list"
        const val URL = "bookmarkUrl"
        const val PROJECT = "project"
        /** A list's title: [TITLE] was a note's or a list's, before notes lost theirs. Earlier versions leave it out. */
        const val LIST_TITLE = "listTitle"
    }
}
