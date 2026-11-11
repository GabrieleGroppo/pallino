package com.gabriele.pallino.logic.transfer

import com.gabriele.pallino.data.Backup
import com.gabriele.pallino.data.Space
import com.gabriele.pallino.data.transfer.ImportFiles
import com.gabriele.pallino.data.transfer.ImportResult
import com.gabriele.pallino.data.transfer.ImportedFile
import com.gabriele.pallino.data.transfer.TransferRepository
import com.gabriele.pallino.data.orNullLogged

/** What came of a picked file. */
sealed interface PickedFile {
    /** A backup: nothing is added until the screen says so. */
    data class BackupFound(val contents: Backup.Contents) : PickedFile
    /** Done (notes imported) or not possible: what to tell the user. */
    data class Message(val text: String) : PickedFile
}

/**
 * Import, from Profile or the welcome screen: notes (one .md or .pallino, or a .zip of them as "Export all notes"
 * makes) go to [Space] at once; a backup is handed back to be confirmed, then added with [TransferRepository.importBackup].
 */
class ImportPickedFile(private val transfer: TransferRepository) {
    suspend operator fun invoke(name: String, bytes: ByteArray, space: Space): PickedFile =
        when (val file = runCatching { ImportFiles.read(name, bytes) }.orNullLogged("reading $name")) {
            null -> PickedFile.Message("Couldn’t import this file")
            is ImportedFile.BackupFile -> PickedFile.BackupFound(file.contents)
            is ImportedFile.Notes -> {
                transfer.importNotes(file.notes, space.id)
                val n = file.notes.size
                PickedFile.Message(
                    if (n == 1 && !name.endsWith(".zip", ignoreCase = true)) "Note imported into ${space.name}"
                    else "$n " + (if (n == 1) "note" else "notes") + " imported into ${space.name}",
                )
            }
            ImportedFile.EmptyZip -> PickedFile.Message("No notes (.md or .pallino) in this zip")
            ImportedFile.Unknown -> PickedFile.Message("Pick a Pallino backup (.json), a note (.md or .pallino) or a zip of notes")
        }
}

/** "3 tasks and 1 note added", or that the backup brought nothing new. */
fun addedMessage(result: ImportResult): String {
    fun count(n: Int, what: String) = "$n $what" + if (n == 1) "" else "s"
    val added = listOfNotNull(count(result.tasks, "task").takeIf { result.tasks > 0 }, count(result.notes, "note").takeIf { result.notes > 0 })
    return if (added.isEmpty()) "Nothing new: it was all here already" else added.joinToString(" and ") + " added"
}
