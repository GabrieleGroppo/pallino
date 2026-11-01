package com.gabriele.pallino.data.transfer

import com.gabriele.pallino.data.Backup
import com.gabriele.pallino.data.ImportedNote
import com.gabriele.pallino.logic.isNoteFile
import com.gabriele.pallino.logic.notesFromZip
import com.gabriele.pallino.logic.parseNoteMarkdown

/** What a picked file turned out to be. */
sealed interface ImportedFile {
    /** One note (.md or .pallino), or a zip of them as "Export all notes" makes. */
    data class Notes(val notes: List<ImportedNote>) : ImportedFile
    /** A Pallino backup (or the demo). */
    data class BackupFile(val contents: Backup.Contents) : ImportedFile
    /** A zip with no notes in it. */
    data object EmptyZip : ImportedFile
    data object Unknown : ImportedFile
}

/** Reads a picked file: nothing is imported yet. Throws on a file that claims to be one of these and isn't. */
object ImportFiles {
    fun read(name: String, bytes: ByteArray): ImportedFile {
        val isZip = bytes.size > 3 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()
        if (isZip) return notesFromZip(bytes).let { if (it.isEmpty()) ImportedFile.EmptyZip else ImportedFile.Notes(it) }
        val text = bytes.toString(Charsets.UTF_8)
        return when {
            Backup.isBackup(text) -> ImportedFile.BackupFile(Backup.read(text))
            isNoteFile(name) -> {
                val title = name.substringBeforeLast('.').replace('-', ' ').replaceFirstChar { it.uppercase() }
                ImportedFile.Notes(listOf(parseNoteMarkdown(text, title)))
            }
            else -> ImportedFile.Unknown
        }
    }
}
