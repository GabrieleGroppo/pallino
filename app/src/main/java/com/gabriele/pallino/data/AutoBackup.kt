package com.gabriele.pallino.data

import android.content.Context
import com.gabriele.pallino.data.settings.AppSettings
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.LocalDate

/**
 * The automatic backup: once a day, as the app comes to the screen, a full backup ([Backup.write]) in the app's files
 * (backups/); the newest [KEEP] stay. Off in Profile → Data. Nothing is made for an empty phone (a new start, or after
 * Erase data), so empty days don't push the good ones out. The files stay on the phone.
 */
object AutoBackup {
    const val KEEP = 7
    private const val PREFIX = "pallino-auto-"

    private fun dir(context: Context) = File(context.filesDir, "backups")

    /** The automatic backups on the phone, newest first. */
    fun list(context: Context): List<File> =
        dir(context).listFiles()?.filter { dateOf(it) != null }?.sortedByDescending { it.name }.orEmpty()

    /** The day [file] was made, or null if it isn't an automatic backup. */
    fun dateOf(file: File): LocalDate? = file.name.takeIf { it.startsWith(PREFIX) && it.endsWith(".json") }
        ?.let { runCatching { LocalDate.parse(it.removePrefix(PREFIX).removeSuffix(".json")) }.getOrNull() }

    /** A backup made and still to [write]. */
    class Pending(val file: File, val text: String)

    /**
     * Today's backup, if it's on ([settings]), there is a user and something to keep, and it isn't made yet; null when
     * nothing is due. [backup] makes the text; [write] can go off the main thread.
     */
    suspend fun due(
        context: Context, settings: AppSettings, hasOwnData: Boolean, today: LocalDate = LocalDate.now(), backup: suspend () -> String,
    ): Pending? {
        if (!settings.autoBackup || !settings.hasUser || !hasOwnData) return null
        val file = File(dir(context), "$PREFIX$today.json")
        if (file.exists()) return null
        return Pending(file, backup())
    }

    /** Writes [p] whole or not at all (it throws, and the old file stays), then keeps only the newest [KEEP]. */
    fun write(context: Context, p: Pending) {
        Files.createDirectories(p.file.toPath().parent)
        val tmp = File(p.file.path + ".tmp")
        tmp.writeText(p.text)
        Files.move(tmp.toPath(), p.file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        list(context).drop(KEEP).forEach { Files.deleteIfExists(it.toPath()) }
    }

    fun deleteAll(context: Context) = list(context).forEach { Files.deleteIfExists(it.toPath()) }
}
