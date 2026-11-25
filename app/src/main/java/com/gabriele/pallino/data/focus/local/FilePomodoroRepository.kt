package com.gabriele.pallino.data.focus.local

import android.util.AtomicFile
import com.gabriele.pallino.data.focus.PomodoroRepository
import com.gabriele.pallino.data.focus.PomodoroTimer
import com.gabriele.pallino.data.settings.PomodoroLengths
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.time.Duration
import java.time.Instant

/**
 * The timer as JSON in [file], under Android's noBackupFilesDir: a pomodoro going on one phone means nothing on
 * another. It is read once, then kept in memory; each change is written at once. With nothing going, no file.
 */
class FilePomodoroRepository(file: File, private val io: CoroutineDispatcher = Dispatchers.IO) : PomodoroRepository {
    private val stored = AtomicFile(file)
    private val lock = Mutex()

    /** Null until the file has been read. */
    private val timer = MutableStateFlow<PomodoroTimer?>(null)

    private suspend fun loaded(): PomodoroTimer = timer.value ?: lock.withLock {
        timer.value ?: withContext(io) { read() }.also { timer.value = it }
    }

    override fun observeTimer(): Flow<PomodoroTimer> = flow {
        loaded()
        emitAll(timer.filterNotNull())
    }

    override suspend fun getTimer(): PomodoroTimer = loaded()

    override suspend fun setTimer(timer: PomodoroTimer) = lock.withLock {
        this.timer.value = timer
        withContext(io) { write(timer) }
    }

    /** What was written; stopped when there is nothing, or something this version can't read. */
    private fun read(): PomodoroTimer = runCatching { parse(JSONObject(stored.readFully().decodeToString())) }.getOrNull()
        ?: PomodoroTimer.Stopped

    private fun write(t: PomodoroTimer) {
        val json = json(t) ?: return stored.delete()
        val out = try {
            stored.startWrite()
        } catch (_: IOException) {
            return
        }
        try {
            out.write(json.toString().encodeToByteArray())
            stored.finishWrite(out)
        } catch (_: IOException) {
            stored.failWrite(out)
        }
    }

    private fun json(t: PomodoroTimer): JSONObject? = when (t) {
        PomodoroTimer.Stopped -> null
        is PomodoroTimer.Running -> lengths(t.lengths).put(STATE, RUNNING).put(STARTED_AT, t.startedAt.toEpochMilli())
        is PomodoroTimer.Paused -> lengths(t.lengths).put(STATE, PAUSED).put(ELAPSED, t.elapsed.toMillis())
    }

    private fun lengths(l: PomodoroLengths) = JSONObject().put(VERSION, CURRENT).put(FOCUS, l.focusMinutes).put(BREAK, l.breakMinutes)

    /** A timer from a later version, which this one can't be sure to read, is left out. */
    private fun parse(j: JSONObject): PomodoroTimer? {
        if (j.optInt(VERSION) != CURRENT) return null
        val lengths = PomodoroLengths.read("${j.optInt(FOCUS)} ${j.optInt(BREAK)}")
        return when (j.optString(STATE)) {
            RUNNING -> PomodoroTimer.Running(Instant.ofEpochMilli(j.getLong(STARTED_AT)), lengths)
            PAUSED -> PomodoroTimer.Paused(Duration.ofMillis(j.getLong(ELAPSED)), lengths)
            else -> null
        }
    }

    private companion object {
        const val CURRENT = 1
        const val VERSION = "version"
        const val STATE = "state"
        const val RUNNING = "running"
        const val PAUSED = "paused"
        const val STARTED_AT = "startedAt"
        const val ELAPSED = "elapsed"
        const val FOCUS = "focus"
        const val BREAK = "break"
    }
}
