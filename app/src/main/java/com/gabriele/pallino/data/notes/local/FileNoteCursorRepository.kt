package com.gabriele.pallino.data.notes.local

import android.util.AtomicFile
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.notes.NoteCursor
import com.gabriele.pallino.data.notes.NoteCursorRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException

/**
 * The cursors as JSON in [file], under Android's noBackupFilesDir, the note written in last first; [kept] notes at
 * most. Read once, then kept in memory too. A failure to write stays here and costs at most where the cursor was.
 */
class FileNoteCursorRepository(
    file: File,
    private val kept: Int = KEPT,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : NoteCursorRepository {
    private val stored = AtomicFile(file)
    private val lock = Mutex()
    /** By note, the last written first; null until read. */
    private var cursors: LinkedHashMap<String, NoteCursor>? = null

    override suspend fun read(note: NoteId): NoteCursor? = lock.withLock { all()[note.value] }

    override suspend fun write(note: NoteId, cursor: NoteCursor) = lock.withLock {
        val all = all()
        if (all[note.value] == cursor) return@withLock
        // the last one written goes first; the oldest beyond [kept] go
        val next = LinkedHashMap<String, NoteCursor>()
        next[note.value] = cursor
        all.forEach { (id, c) -> if (id != note.value && next.size < kept) next[id] = c }
        cursors = next
        save(next)
    }

    private suspend fun all(): LinkedHashMap<String, NoteCursor> =
        cursors ?: withContext(io) { runCatching { parse(JSONObject(stored.readFully().decodeToString())) }.getOrNull() ?: LinkedHashMap() }
            .also { cursors = it }

    private suspend fun save(all: Map<String, NoteCursor>) = withContext(io) {
        val notes = JSONArray()
        all.forEach { (id, c) -> notes.put(JSONObject().put(ID, id).put(OFFSET, c.offset).apply { c.item?.let { put(ITEM, it) } }) }
        val out = try {
            stored.startWrite()
        } catch (_: IOException) {
            return@withContext
        }
        try {
            out.write(JSONObject().put(VERSION, CURRENT).put(NOTES, notes).toString().encodeToByteArray())
            stored.finishWrite(out)
        } catch (_: IOException) {
            stored.failWrite(out)
        }
    }

    /** A file from a later version, which this one can't be sure to read, is left out. */
    private fun parse(j: JSONObject): LinkedHashMap<String, NoteCursor>? {
        if (j.optInt(VERSION) != CURRENT) return null
        val notes = j.optJSONArray(NOTES) ?: return null
        val all = LinkedHashMap<String, NoteCursor>()
        for (i in 0 until notes.length()) {
            val o = notes.optJSONObject(i) ?: continue
            val id = o.optString(ID).takeIf { it.isNotEmpty() } ?: continue
            val offset = o.optInt(OFFSET, -1).takeIf { it >= 0 } ?: continue
            all[id] = NoteCursor(offset, o.optInt(ITEM, -1).takeIf { it >= 0 })
        }
        return all
    }

    private companion object {
        /** About as many notes as one goes back to; each takes a few bytes. */
        const val KEPT = 200
        const val CURRENT = 1
        const val VERSION = "version"
        const val NOTES = "notes"
        const val ID = "id"
        const val OFFSET = "offset"
        const val ITEM = "item"
    }
}
