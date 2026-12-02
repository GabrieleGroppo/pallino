package com.gabriele.pallino.data.notes.local

import android.util.AtomicFile
import com.gabriele.pallino.data.NoteId
import com.gabriele.pallino.data.notes.NoteMode
import com.gabriele.pallino.data.notes.NoteModeRepository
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
 * The modes as JSON in [file], under Android's noBackupFilesDir, the one chosen last first; [kept] notes at most. Read
 * once, then kept in memory too. A failure to write stays here and costs at most the mode chosen.
 */
class FileNoteModeRepository(
    file: File,
    private val kept: Int = KEPT,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : NoteModeRepository {
    private val stored = AtomicFile(file)
    private val lock = Mutex()
    /** By note, the last chosen first; null until read. */
    private var modes: LinkedHashMap<String, NoteMode>? = null

    override suspend fun read(note: NoteId): NoteMode? = lock.withLock { all()[note.value] }

    override suspend fun write(note: NoteId, mode: NoteMode) = lock.withLock {
        val all = all()
        if (all[note.value] == mode) return@withLock
        val next = LinkedHashMap<String, NoteMode>()
        next[note.value] = mode
        all.forEach { (id, m) -> if (id != note.value && next.size < kept) next[id] = m }
        modes = next
        save(next)
    }

    private suspend fun all(): LinkedHashMap<String, NoteMode> =
        modes ?: withContext(io) { runCatching { parse(JSONObject(stored.readFully().decodeToString())) }.getOrNull() ?: LinkedHashMap() }
            .also { modes = it }

    private suspend fun save(all: Map<String, NoteMode>) = withContext(io) {
        val notes = JSONArray()
        all.forEach { (id, m) -> notes.put(JSONObject().put(ID, id).put(LOCKED, m.locked).put(WRITING, m.writing.name.lowercase())) }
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

    /** A file from a later version, which this one can't be sure to read, is left out; so is a mode it doesn't know. */
    private fun parse(j: JSONObject): LinkedHashMap<String, NoteMode>? {
        if (j.optInt(VERSION) != CURRENT) return null
        val notes = j.optJSONArray(NOTES) ?: return null
        val all = LinkedHashMap<String, NoteMode>()
        for (i in 0 until notes.length()) {
            val o = notes.optJSONObject(i) ?: continue
            val id = o.optString(ID).takeIf { it.isNotEmpty() } ?: continue
            val writing = NoteMode.Writing.entries.firstOrNull { it.name.lowercase() == o.optString(WRITING) } ?: continue
            all[id] = NoteMode(o.optBoolean(LOCKED), writing)
        }
        return all
    }

    private companion object {
        /** Far more notes than one gives a mode of their own; each takes a few bytes. */
        const val KEPT = 2000
        const val CURRENT = 1
        const val VERSION = "version"
        const val NOTES = "notes"
        const val ID = "id"
        const val LOCKED = "locked"
        const val WRITING = "writing"
    }
}
