package com.gabriele.pallino.data.spaces.local

import android.util.AtomicFile
import com.gabriele.pallino.data.SpaceId
import com.gabriele.pallino.data.spaces.FoldedSpacesRepository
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
 * The spaces folded away as JSON in [file], under Android's noBackupFilesDir. Read once, then kept in memory too. A
 * failure to write stays here and costs at most how the menu was left.
 */
class FileFoldedSpacesRepository(file: File, private val io: CoroutineDispatcher = Dispatchers.IO) : FoldedSpacesRepository {
    private val stored = AtomicFile(file)
    private val lock = Mutex()
    /** Null until read. */
    private var folded: Set<SpaceId>? = null

    override suspend fun read(): Set<SpaceId> = lock.withLock { all() }

    override suspend fun write(folded: Set<SpaceId>) = lock.withLock {
        if (all() == folded) return@withLock
        this.folded = folded
        save(folded)
    }

    private suspend fun all(): Set<SpaceId> =
        folded ?: withContext(io) { runCatching { parse(JSONObject(stored.readFully().decodeToString())) }.getOrNull().orEmpty() }
            .also { folded = it }

    private suspend fun save(all: Set<SpaceId>) = withContext(io) {
        val out = try {
            stored.startWrite()
        } catch (_: IOException) {
            return@withContext
        }
        try {
            out.write(JSONObject().put(VERSION, CURRENT).put(FOLDED, JSONArray(all.map { it.value })).toString().encodeToByteArray())
            stored.finishWrite(out)
        } catch (_: IOException) {
            stored.failWrite(out)
        }
    }

    /** A file from a later version, which this one can't be sure to read, is left out. */
    private fun parse(j: JSONObject): Set<SpaceId>? {
        if (j.optInt(VERSION) != CURRENT) return null
        val ids = j.optJSONArray(FOLDED) ?: return null
        return (0 until ids.length()).mapNotNull { i -> ids.optString(i).takeIf { it.isNotEmpty() }?.let(::SpaceId) }.toSet()
    }

    private companion object {
        const val CURRENT = 1
        const val VERSION = "version"
        const val FOLDED = "folded"
    }
}
